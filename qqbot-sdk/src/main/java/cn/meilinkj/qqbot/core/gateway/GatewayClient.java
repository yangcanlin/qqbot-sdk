package cn.meilinkj.qqbot.core.gateway;

import com.fasterxml.jackson.databind.JsonNode;
import cn.meilinkj.qqbot.core.QQBotConfig;
import cn.meilinkj.qqbot.core.auth.AccessTokenManager;
import cn.meilinkj.qqbot.core.event.QQBotEventBus;
import cn.meilinkj.qqbot.core.exception.ApiException;
import cn.meilinkj.qqbot.core.exception.QQBotAuthException;
import cn.meilinkj.qqbot.core.http.HttpApiClient;
import org.java_websocket.client.WebSocketClient;
import org.java_websocket.handshake.ServerHandshake;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Gateway WSS 长连接客户端。完整实现官方连接维护流程：
 * <a href="https://bot.q.qq.com/wiki/develop/api-v2/dev-prepare/interface-framework/event-emit.html#websocket方式">WebSocket 方式</a>
 *
 * <ol>
 *   <li>GET /gateway 获取 WSS 接入点（<a href="https://bot.q.qq.com/wiki/develop/api-v2/openapi/wss/url_get.html">获取通用 WSS 接入点</a>）</li>
 *   <li>连接成功收到 OpCode 10 Hello（heartbeat_interval 毫秒）</li>
 *   <li>发送 OpCode 2 Identify（token="QQBot {AccessToken}"、intents、shard），成功收到 READY</li>
 *   <li>按周期发送 OpCode 1 Heartbeat（d=最新 s，首次为 null），收到 OpCode 11 HeartbeatACK</li>
 *   <li>断线后指数退避重连，优先 OpCode 6 Resume（session_id + seq）补发遗漏事件，收到 RESUMED</li>
 *   <li>关闭码处理对齐 <a href="https://bot.q.qq.com/wiki/develop/api-v2/openapi/error/error.html#websocket-错误码">WebSocket 错误码</a>：
 *       4009 重新 resume；4914/4915 与 RESUME/IDENTIFY 均不可重试的 4xxx 配置类关闭码停止连接；其他按规则重新 identify</li>
 *   <li>不可恢复错误（凭证永久错误、配置类关闭码、同一错误码连续达到
 *       {@code reconnectSameErrorLimit} 次的熔断）触发 {@code QQBotAuthException}/{@link GatewayLifecycleListener#onFatal}
 *       后停止重连，修复配置后重新调用 {@link #start()} 恢复</li>
 * </ol>
 */
public class GatewayClient {

    private static final Logger log = LoggerFactory.getLogger(GatewayClient.class);

    private final QQBotConfig config;
    private final AccessTokenManager tokenManager;
    private final HttpApiClient http;
    private final QQBotEventBus bus;
    private final ScheduledExecutorService scheduler;

    private final AtomicLong lastSeq = new AtomicLong(-1);
    private final AtomicInteger reconnectAttempts = new AtomicInteger();
    private final Object lock = new Object();
    private final List<GatewayLifecycleListener> lifecycleListeners = new CopyOnWriteArrayList<>();

    private volatile WebSocketClient socket;
    private volatile String sessionId;
    private volatile long heartbeatIntervalMs;
    private volatile long lastAckTimeMs;
    private volatile boolean closed;
    private volatile boolean forceIdentify;
    private volatile boolean fatal;
    private volatile int fatalCode;
    private volatile String fatalReason;
    /** 熔断跟踪：上一次带错误码的失败标识与连续次数，连接成功或错误变化时重置。 */
    private String lastErrorKey;
    private int sameErrorStreak;
    private volatile ScheduledFuture<?> heartbeatTask;
    /** 连接代际：只有最新一次连接的断开事件才会触发重连，避免 stop/start 交错产生孤儿连接。 */
    private final AtomicLong connectGeneration = new AtomicLong();

    public GatewayClient(QQBotConfig config, AccessTokenManager tokenManager,
                         HttpApiClient http, QQBotEventBus bus) {
        this.config = config;
        this.tokenManager = tokenManager;
        this.http = http;
        this.bus = bus;
        this.scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "qqbot-gateway");
            t.setDaemon(true);
            return t;
        });
    }

    /** 启动网关连接（异步，自动重连）。若此前因不可恢复错误停连，调用后清除终态并重新连接。 */
    public void start() {
        synchronized (this) {
            closed = false;
            if (fatal) {
                fatal = false;
                fatalCode = 0;
                fatalReason = null;
                reconnectAttempts.set(0);
                resetErrorTracking();
                log.info("网关从不可恢复终态重新启动");
            }
        }
        scheduler.execute(this::connectNew);
    }

    /** 注册生命周期回调（连接成功/重连计划/致命错误停连/关闭）。 */
    public void addLifecycleListener(GatewayLifecycleListener listener) {
        lifecycleListeners.add(Objects.requireNonNull(listener, "listener 不能为空"));
    }

    /** 注销生命周期回调；实例释放时由上层调用，避免回调持有者泄漏。 */
    public void removeLifecycleListener(GatewayLifecycleListener listener) {
        lifecycleListeners.remove(listener);
    }

    /** 是否因不可恢复错误停止重连。 */
    public boolean isFatal() {
        return fatal;
    }

    /** 触发停连的平台业务错误码或 WS 关闭码（0 表示无法判定）。 */
    public int getFatalCode() {
        return fatalCode;
    }

    /** 触发停连的原因描述。 */
    public String getFatalReason() {
        return fatalReason;
    }

    /**
     * 主动断开：停止心跳与重连并关闭连接，但保留调度线程与会话状态，
     * 之后重新 {@link #start()} 会按官方流程 Resume 或重新 Identify。
     */
    public void disconnect() {
        closed = true;
        stopHeartbeat();
        // 作废当前连接：迟到的 onClose 不再触发重连，紧随其后的 start() 只建一条连接
        connectGeneration.incrementAndGet();
        closeSocket(1000, "client disconnect");
    }

    /** 关闭连接并停止重连。 */
    public void shutdown() {
        closed = true;
        scheduler.shutdownNow();
        WebSocketClient current = socket;
        if (current != null) {
            current.close(1000, "client shutdown");
        }
        for (GatewayLifecycleListener listener : lifecycleListeners) {
            try {
                listener.onShutdown();
            } catch (Exception e) {
                log.warn("网关生命周期回调异常: {}", e.getMessage());
            }
        }
    }

    public boolean isConnected() {
        WebSocketClient current = socket;
        return current != null && current.isOpen();
    }

    public String getSessionId() {
        return sessionId;
    }

    /** 客户端收到的最新下行序列号 s（-1 表示尚未收到）。 */
    public long getLastSeq() {
        return lastSeq.get();
    }

    private void connectNew() {
        if (closed) {
            return;
        }
        try {
            JsonNode gateway = http.executeRaw("GET", "/gateway", null);
            String url = gateway.get("url").asText();
            log.info("连接 QQ 机器人网关: {}", url);
            // 代际先自增：随后旧连接的断开事件会因为不是当前代际而被忽略，
            // 不会再排一次重连；同时把还没关死的旧连接关掉，避免它带着新代际继续收事件变成孤儿连接
            long generation = connectGeneration.incrementAndGet();
            closeSocket(1000, "superseded by new connection");
            WebSocketClient client = new InnerClient(URI.create(url), generation);
            // 关闭 Java-WebSocket 内置丢连检测，使用官方心跳机制维护连接
            client.setConnectionLostTimeout(0);
            synchronized (lock) {
                socket = client;
            }
            client.connect();
        } catch (Exception e) {
            if (e instanceof QQBotAuthException authEx && authEx.isFatal()) {
                markFatal(authEx.getPlatformCode(), "凭证永久错误，请核对 appId/appSecret 与机器人状态: "
                        + e.getMessage());
                return;
            }
            log.error("获取网关接入点失败: {}", e.getMessage());
            scheduleReconnect(errorKeyOf(e), errorCodeOf(e));
        }
    }

    private void handlePayload(String message) {
        Payload payload;
        try {
            payload = Payload.parse(message);
        } catch (Exception e) {
            log.warn("无法解析网关 payload: {}", message, e);
            return;
        }
        OpCode op = OpCode.fromCode(payload.getOp());
        if (op == null) {
            log.warn("未知 opcode: {}", payload.getOp());
            return;
        }
        switch (op) {
            case HELLO -> onHello(payload);
            case DISPATCH -> onDispatch(payload);
            case HEARTBEAT_ACK -> lastAckTimeMs = System.currentTimeMillis();
            case HEARTBEAT -> send(Payload.heartbeat(currentSeq()));
            case RECONNECT -> {
                log.info("收到 OpCode 7 Reconnect，服务端要求重新连接");
                closeSocket(1000, "server reconnect");
            }
            case INVALID_SESSION -> {
                log.warn("收到 OpCode 9 Invalid Session，将重新 Identify");
                sessionId = null;
                forceIdentify = true;
                closeSocket(1000, "invalid session");
            }
            default -> log.debug("忽略 opcode {} payload={}", op, message);
        }
    }

    private void onHello(Payload payload) {
        JsonNode d = payload.getD();
        heartbeatIntervalMs = d != null && d.has("heartbeat_interval")
                ? d.get("heartbeat_interval").asLong() : 45_000;
        lastAckTimeMs = System.currentTimeMillis();
        log.info("收到 Hello，心跳周期 {}ms", heartbeatIntervalMs);
        startHeartbeat();
        if (sessionId != null && !forceIdentify) {
            log.info("尝试 Resume 会话 {} seq={}", sessionId, currentSeq());
            send(Payload.resume(tokenManager.getToken(), sessionId, lastSeq.get()));
        } else {
            forceIdentify = false;
            log.info("发送 Identify，intents={} shard={}", config.getIntents(),
                    java.util.Arrays.toString(config.getShard()));
            send(Payload.identify(tokenManager.getToken(), config.getIntents(), config.getShard()));
        }
    }

    private void onDispatch(Payload payload) {
        if (payload.getS() != null) {
            lastSeq.set(payload.getS());
        }
        if ("READY".equals(payload.getT())) {
            JsonNode d = payload.getD();
            sessionId = d != null && d.has("session_id") ? d.get("session_id").asText() : null;
            reconnectAttempts.set(0);
            resetErrorTracking();
            log.info("鉴权成功 READY，session_id={}", sessionId);
            notifyConnected(sessionId, false);
        } else if ("RESUMED".equals(payload.getT())) {
            reconnectAttempts.set(0);
            resetErrorTracking();
            log.info("会话恢复成功 RESUMED");
            notifyConnected(sessionId, true);
        }
        bus.dispatch(payload);
    }

    private void startHeartbeat() {
        stopHeartbeat();
        heartbeatTask = scheduler.scheduleAtFixedRate(() -> {
            WebSocketClient current = socket;
            if (current == null || !current.isOpen()) {
                return;
            }
            long now = System.currentTimeMillis();
            if (heartbeatIntervalMs > 0 && now - lastAckTimeMs > heartbeatIntervalMs * 2) {
                log.warn("超过 2 个心跳周期未收到 HeartbeatACK，主动重连");
                closeSocket(1000, "heartbeat timeout");
                return;
            }
            send(Payload.heartbeat(currentSeq()));
        }, heartbeatIntervalMs, heartbeatIntervalMs, TimeUnit.MILLISECONDS);
    }

    private void stopHeartbeat() {
        if (heartbeatTask != null) {
            heartbeatTask.cancel(false);
            heartbeatTask = null;
        }
    }

    private Long currentSeq() {
        long seq = lastSeq.get();
        return seq < 0 ? null : seq;
    }

    private void send(Payload payload) {
        WebSocketClient current = socket;
        if (current != null && current.isOpen()) {
            current.send(payload.toJson());
        }
    }

    private void closeSocket(int code, String reason) {
        WebSocketClient current = socket;
        if (current != null) {
            try {
                current.close(code, reason);
            } catch (Exception e) {
                log.debug("关闭连接异常: {}", e.getMessage());
            }
        }
    }

    private void onSocketClosed(long generation, int code, String reason, boolean remote) {
        if (generation != connectGeneration.get()) {
            log.debug("忽略过期连接的断开事件 gen={} 当前 gen={} code={}",
                    generation, connectGeneration.get(), code);
            return;
        }
        stopHeartbeat();
        if (closed) {
            return;
        }
        log.warn("网关连接断开 code={} reason={} remote={}", code, reason, remote);
        if (WsCloseCode.isFatal(code)) {
            markFatal(code, "不可恢复错误 code=" + code
                    + "（4914=机器人已下架/4915=机器人已封禁），停止连接，请联系官方处理");
            return;
        }
        if (WsCloseCode.isConfigFatal(code)) {
            markFatal(code, "配置类关闭码 code=" + code
                    + "（官方：RESUME/IDENTIFY 均不可重试），请检查 intents/shard/version 或补平台权限");
            return;
        }
        if (code == WsCloseCode.INVALID_SESSION || code == WsCloseCode.INVALID_SEQ) {
            // 4006 无效 session / 4007 seq 错误：不可 resume，需重新 identify
            sessionId = null;
            forceIdentify = true;
        } else if (sessionId != null && !WsCloseCode.canResume(code) && code >= 4000) {
            // 其他 4xxx 错误按官方建议重新 identify
            sessionId = null;
            forceIdentify = true;
        }
        scheduleReconnect(code >= 4000 ? "ws:" + code : null, code >= 4000 ? code : 0);
    }

    /** 熔断跟踪入口：同一 errorKey 的连续失败计数；errorKey 为 null（无错误码）时重置计数。 */
    private synchronized void scheduleReconnect(String errorKey, int errorCode) {
        if (closed || fatal) {
            return;
        }
        if (errorKey == null) {
            resetErrorTracking();
        } else {
            int limit = config.getReconnectSameErrorLimit();
            boolean same = errorKey.equals(lastErrorKey);
            int streak = same ? sameErrorStreak + 1 : 1;
            if (limit > 0 && streak >= limit) {
                markFatal(errorCode, "同一错误 " + errorKey + " 连续失败 " + streak
                        + " 次，重连已熔断，需人工排查后重新 start()");
                return;
            }
            lastErrorKey = errorKey;
            sameErrorStreak = streak;
        }
        int attempt = reconnectAttempts.incrementAndGet();
        long delay = Math.min(config.getReconnectMaxDelayMs(),
                config.getReconnectBaseDelayMs() * (1L << Math.min(attempt - 1, 16)));
        delay += ThreadLocalRandom.current().nextLong(delay / 2 + 1);
        String mode = sessionId != null && !forceIdentify ? "resume" : "identify";
        log.info("{}ms 后第 {} 次重连（{}）", delay, attempt, mode);
        for (GatewayLifecycleListener listener : lifecycleListeners) {
            try {
                listener.onReconnecting(attempt, delay, mode);
            } catch (Exception e) {
                log.warn("网关生命周期回调异常: {}", e.getMessage());
            }
        }
        try {
            scheduler.schedule(this::connectNew, delay, TimeUnit.MILLISECONDS);
        } catch (java.util.concurrent.RejectedExecutionException e) {
            log.debug("调度器已关闭，取消重连");
        }
    }

    /** 进入不可恢复终态：停止重连并回调 onFatal，等待人工修复后重新 start()。 */
    private void markFatal(int code, String message) {
        synchronized (this) {
            if (fatal || closed) {
                return;
            }
            fatal = true;
            closed = true;
            fatalCode = code;
            fatalReason = message;
        }
        stopHeartbeat();
        log.error("网关不可恢复错误，停止重连: {}", message);
        for (GatewayLifecycleListener listener : lifecycleListeners) {
            try {
                listener.onFatal(code, message);
            } catch (Exception e) {
                log.warn("网关生命周期回调异常: {}", e.getMessage());
            }
        }
    }

    private void resetErrorTracking() {
        lastErrorKey = null;
        sameErrorStreak = 0;
    }

    private void notifyConnected(String sessionId, boolean resumed) {
        for (GatewayLifecycleListener listener : lifecycleListeners) {
            try {
                listener.onConnected(sessionId, resumed);
            } catch (Exception e) {
                log.warn("网关生命周期回调异常: {}", e.getMessage());
            }
        }
    }

    /** 熔断用错误标识：仅业务/平台错误码参与同码计数，网络类异常返回 null 不计数。 */
    private static String errorKeyOf(Exception e) {
        if (e instanceof QQBotAuthException auth) {
            return "auth:" + auth.getPlatformCode();
        }
        if (e instanceof ApiException api) {
            return "api:" + api.getErrCode();
        }
        return null;
    }

    private static int errorCodeOf(Exception e) {
        if (e instanceof QQBotAuthException auth) {
            return auth.getPlatformCode();
        }
        if (e instanceof ApiException api) {
            return (int) api.getErrCode();
        }
        return 0;
    }

    private class InnerClient extends WebSocketClient {

        private final long generation;

        InnerClient(URI serverUri, long generation) {
            super(serverUri);
            this.generation = generation;
        }

        @Override
        public void onOpen(ServerHandshake handshake) {
            log.info("网关 WebSocket 已建立，等待 Hello");
        }

        @Override
        public void onMessage(String message) {
            // 本回调跑在 WS 读线程上：异常逃逸会让读线程退出、连接哑掉，所以这里必须兜住
            try {
                handlePayload(message);
            } catch (Throwable t) {
                log.error("网关下行处理异常，已忽略本条消息: {}", t.getMessage(), t);
            }
        }

        @Override
        public void onClose(int code, String reason, boolean remote) {
            try {
                onSocketClosed(generation, code, reason, remote);
            } catch (Throwable t) {
                log.error("网关断开处理异常 code={}: {}", code, t.getMessage(), t);
            }
        }

        @Override
        public void onError(Exception ex) {
            log.error("网关 WebSocket 异常: {}", ex.getMessage(), ex);
        }
    }
}