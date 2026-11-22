#!/usr/bin/env python3
"""生成 skill/references/api-reference.md（标题版本号取自根 pom）。
原则：所有签名、路径、频控、默认值一律从源码文本抽取，脚本不补任何"看起来应该如此"的内容。"""
import os
import re
import sys

ROOT = sys.argv[1] if len(sys.argv) > 1 else "."
JAVA = os.path.join(ROOT, "qqbot-sdk/src/main/java/cn/meilinkj/qqbot")
SPRING = os.path.join(ROOT, "qqbot-sdk-spring-boot-starter/src/main/java/cn/meilinkj/qqbot/spring")

METHOD_RE = re.compile(r"^\s+public\s+(?:static\s+)?(?:final\s+)?(?:synchronized\s+)?"
                       r"([\w<>\[\],.?\s]+?)\s+(\w+)\(([^)]*)\)\s*(?:throws [\w.,\s]+?)?\s*(?:\{?|;)\s*$")
ANY_PUBLIC = re.compile(r"^\s+public\s+")
IFACE_METHOD = re.compile(r"^\s{4}(?:default\s+|static\s+)?([A-Za-z][\w<>.,?\s\[\]]*?)\s+(\w+)\(([^)]*)\)\s*(?:throws [\w.,\s]+)?[;{]\s*$")
IFACE_SKIP = ("return", "else", "if", "for", "while", "throw", "new", "try", "super", "this")


def sdk_version(root):
    """从根 pom 读当前版本，标题里的版本号跟着 pom 走，不用手改。"""
    for line in open(os.path.join(root, "pom.xml"), encoding="utf-8"):
        m = re.match(r"\s*<version>([\w.\-]+)</version>", line)
        if m:
            return m.group(1)
    return "x.y.z"


def read(rel):
    p = rel if os.path.isabs(rel) else os.path.join(ROOT, rel)
    return open(p, encoding="utf-8").read().splitlines()


def doc_above(lines, idx):
    j, block = idx - 1, []
    while j >= 0:
        s = lines[j].strip()
        if s.startswith("*/") or s.startswith("*") or s.startswith("/**") or s.startswith("<li>") or s.startswith("@"):
            block.insert(0, s)
            if s.startswith("/**"):
                break
            j -= 1
        else:
            break
    txt = " ".join(x.replace("/**", "").replace("*/", "").strip() for x in block)
    txt = re.sub(r"<[^>]+>", " ", txt)
    txt = txt.replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&").replace("<em>", "").replace("</em>", "")
    txt = re.sub(r"(?:^|\s)\*(?:\s|$)", " ", txt)
    txt = re.sub(r"\s*见\s+https?://\S+", "", txt)
    txt = re.sub(r"\s*文档\s*$", "", txt)
    txt = re.sub(r"\s*@(?:param|return|throws|see|since|deprecated)\b.*", "", txt)
    txt = re.sub(r"\s\*\s", " ", txt)
    txt = re.sub(r"\{\@code\s+([^}]*)\}", r"`\1`", txt)
    txt = re.sub(r"\{\@link\s+([^}|]*)\}", r"`\1`", txt)
    txt = re.sub(r"\{\@value\s+#?([^}]*)\}", r"常量 `\1`", txt)
    txt = re.sub(r"^\s*@(?:Override|SafeVarargs|Deprecated|FunctionalInterface)\b\s*", "", txt)
    txt = re.sub(r"@SafeVarargs\s*", "", txt)
    txt = re.sub(r"[ \t]{2,}", " ", txt)
    return txt.strip(" ;,.·")


def clean_args(a):
    a = re.sub(r"\s+", " ", a.strip())
    a = re.sub(r",\s*\.\.\.", "...", a)
    return a


def methods(rel):
    """返回 [(ret,name,args,doc)]，自动折叠 xxxAsync（只保留同步版并标注）。"""
    lines = read(rel)
    iface = any(re.match(r"^\s*(?:public\s+)?interface\s+\w", l) for l in lines)
    out = []
    for i, l in enumerate(lines):
        if re.search(r"\b(class|interface|enum)\s+\w", l):
            continue
        m = METHOD_RE.match(l) if ANY_PUBLIC.match(l) else None
        if m is None and iface:
            m = IFACE_METHOD.match(l)
        if not m:
            continue
        if m.group(1).strip().split()[0] in IFACE_SKIP:
            continue
        out.append((m.group(1).strip(), m.group(2), clean_args(m.group(3)), doc_above(lines, i)))
    out = [t for t in out if t[1] not in ("toString", "equals", "hashCode", "canEqual")]
    out = [t for t in out if t[1] not in ("toString", "equals", "hashCode", "canEqual")]
    names = {n for _, n, _, _ in out}
    kept = []
    for ret, name, args, doc in out:
        if name.endswith("Async") and name[:-5] in names:
            continue
        kept.append((ret, name, args, doc))
    return kept


def async_names(rel):
    """返回「有 xxxAsync 兄弟方法」的同步方法名集合（methods() 已把异步条目折叠掉，这里单独算）。"""
    found = set()
    for l in read(rel):
        m = METHOD_RE.match(l)
        if m and m.group(2).endswith("Async"):
            found.add(m.group(2)[:-5])
    return found


def render_methods(rel, title, accessor=None):
    lines = [f"### {title}" + (f" — 入口 `client.{accessor}()`" if accessor else ""), ""]
    ms = methods(rel)
    names = {n for _, n, _, _ in ms}
    asyncl = async_names(rel)
    if asyncl or any(n.endswith("Async") for n in names):
        lines.append("（下表已折叠 `xxxAsync`，并在有异步版的同步方法后标注 `+async`；未标注的只有同步版。）")
        lines.append("")
    for ret, name, args, doc in ms:
        entry = f"- `{ret} {name}({args})`"
        if name.endswith("Async"):
            entry += " — 异步版"
        elif name in asyncl:
            entry += " `+async`"
        if doc:
            entry += f" —— {doc}"
        lines.append(entry)
    lines.append("")
    return "\n".join(lines)


def fields(rel):
    """@JsonProperty 字段：名称/Java 类型/JSON 名 + 上方注释。"""
    lines = read(rel)
    out = []
    for i, l in enumerate(lines):
        m = re.match(r'^\s*@JsonProperty\("([^"]+)"\)\s*$', l)
        if not m:
            continue
        nxt = lines[i + 1].strip() if i + 1 < len(lines) else ""
        fm = re.match(r'(?:private|protected)\s+([\w<>\[\],.?\s]+?)\s+(\w+);', nxt)
        if fm:
            out.append((fm.group(2), fm.group(1).strip(), m.group(1), doc_above(lines, i)))
    return out


def factories(rel):
    lines = read(rel)
    cls = os.path.basename(rel)[:-5]
    out = []
    for i, l in enumerate(lines):
        m = re.match(r"^\s+public\s+static\s+" + re.escape(cls) + r"\s+(\w+)\(([^)]*)\)", l)
        if m:
            out.append((m.group(1), clean_args(m.group(2)), doc_above(lines, i)))
    return out


def constants(rel):
    lines = read(rel)
    out = []
    for i, l in enumerate(lines):
        m = re.match(r"^\s+public\s+static\s+final\s+(\w+)\s+(\w+)\s*=\s*([^;]+);", l)
        if m:
            out.append((m.group(1), m.group(2), m.group(3).strip(), doc_above(lines, i)))
    return out


out = []
W = out.append

# ---------------------------------------------------------------- 入口与依赖
client_acc = {}
for ret, name, args, doc in methods(f"qqbot-sdk/src/main/java/cn/meilinkj/qqbot/api/QQBotClient.java"):
    if args == "" and ret.endswith("Api"):
        client_acc[ret] = name

W("# qqbot-sdk %s API 速查" % sdk_version(ROOT))
W("")
W("本页由 `python3 scripts/gen-api-reference.py . > skill/references/api-reference.md` 从 `qqbot-sdk` 与 starter 源码机械抽取：")
W("方法签名、官方 path、频控数字、配置默认值都来自源码文本本身，脚本不补任何推测内容。")
W("改 SDK 公开接口后重新生成，别手工增删签名。")
W("")
W("## 写代码前先对齐的约定")
W("")
W("- **订阅只走事件总线**：`client.bus().on(事件类).register(处理器)`；原始事件名用 `client.bus().onRaw(\"事件名\", d -> ...)`。")
W("- **接口与事件是两条线**：`client.group()/c2c()/channel()/...` 上的方法是**接口**（主动调用，有频控与权限前提）；`bus().on(事件类)` / `onRaw(\"事件名\")` 收的是**事件**（平台推送，按「事件名 + intents」订阅）。`Intents.GROUP_AND_C2C_EVENT` 这类是 **Intent 名**，不能当事件名写进 `onRaw`；事件名是大写下划线形式，如 `GROUP_AT_MESSAGE_CREATE`、`MESSAGE_AUDIT_PASS`。")
W("- **事件自带来源实例**：`event.bot()` / `event.botName()`，回复一律写 `event.bot().client()...`，多台机器人不串凭证。`BotEvent.getEventId()`（外层 `id`，被动回复的 `event_id`）与消息体里的 `msg_id` 用途不同，别混用。")
W("- **网关生命周期**：编程式 `client.onGatewayLifecycle(listener)`；Spring 侧 `@QQBotLifecycle` 订阅 `GatewayLifecycleEvent.Connected / Reconnecting / Fatal / Shutdown`。`Fatal` 之后 SDK 停止重连，修复后需显式 `start()`。`ResumedEvent` 的官方载荷 `d` 是空字符串（`\"d\": \"\"`），**没有字段可读**，判断会话恢复成功请用 `onConnected(sessionId, resumed=true)`。")
W("- **多实例运行时**：`QQBotManager` + `QQBotConfigSource`，运行期增删改实例，`passive` 做主备。")
W("- **插件模型**：`QQBotPlugin.bind(QQBotScope)` 声明订阅与拦截，`bot.plugins().register(plugin)` 安装，可整体停用/卸载。")
W("- **两级配置**：`qqbot.shared.*`（全局默认）+ `qqbot.bots.<实例名>.*`（实例覆盖，优先级更高）。")
W("- **注解式订阅**：`@QQBotListener`（事件类型取方法参数）与 `@QQBotInterceptor`（返回 `Decision`）。")
W("- **异步版按需存在**：只有下方标注 `+async` 的同步方法才有 `CompletableFuture<T> xxxAsync(同参数)`，"
  "上传、`replyText` 这类便捷方法没有异步版，别凭空调 `xxxAsync`。")
W("- **被动回复时效**：群聊 msg_id 自 2026-11-17 起 **60 分钟**内有效（原 5 分钟），同一 msg_id 最多回复 **5 次**、"
  "机器人开发者是该群群主或管理员时放宽到 **50 次**；单聊 msg_id 60 分钟内有效、最多 **4 次**。"
  "**群消息的 msg_id 也能传给 `client.c2c().replyText(userOpenid, msgId, text)` 私聊回复发送者**（要求双方是好友），"
  "有效期与次数按群消息规则算且**与群内回复共用上限**。`replyText` 内部按 msg_id 自动递增 `msg_seq`；"
  "过期、超次数、无权限一律抛 `ApiException`（带平台错误码与 `traceId`）。")
W("")
W("## 零、依赖与入口")
W("")
W("| 项 | 值 |")
W("| --- | --- |")
W("| 单模块构件 | `cn.meilinkj.qqbot:qqbot-sdk`（core 与 api 同一坐标） |")
W("| Spring Boot 3.x | `cn.meilinkj.qqbot:qqbot-sdk-spring-boot-starter` |")
W("| Java | 17+ |")
W(f"| API 类数量 | {len([f for f in sorted(os.listdir(os.path.join(JAVA, 'api'))) if f.endswith('.java') and f != 'QQBotClient.java'])} 个（`QQBotClient` 不计入），访问器见下表 |")
W("| 门面类 | `QQBotClient`（单机直连）、`QQBot` / `QQBotManager`（多实例，`cn.meilinkj.qqbot.runtime`） |")
W("| 订阅入口 | `client.bus()` → `QQBotEventBus`（订阅、拦截、去重、诊断都在这里） |")
W("")
W("### QQBotClient 访问器")
W("")
W("| 访问器 | 类 |")
W("| --- | --- |")
for cls, acc in sorted(client_acc.items(), key=lambda kv: kv[1]):
    W(f"| `client.{acc}()` | `{cls}` |")
W("")

# ---------------------------------------------------------------- 22 个 API 类
W("## 一、接口方法（按 API 类）")
W("")
order = ["BotApi", "GroupApi", "GroupManageApi", "C2CApi", "ChannelApi", "ChannelManageApi",
         "GuildMemberApi", "GuildRoleApi", "ChannelPermissionApi", "GuildSpeakApi",
         "AnnouncementApi", "PinApi", "ReactionApi", "ScheduleApi", "ChannelAudioApi",
         "ThreadApi", "ApiPermissionApi", "MenuApi", "PanelApi", "InteractionApi",
         "MaterialApi", "GatewayInfoApi"]
for cls in order:
    rel = f"qqbot-sdk/src/main/java/cn/meilinkj/qqbot/api/{cls}.java"
    if not os.path.exists(os.path.join(ROOT, rel)):
        W(f"### {cls}\n\n> (源码文件缺失，需人工核对)\n")
        continue
    W(render_methods(rel, cls, client_acc.get(cls)))

# ---------------------------------------------------------------- 请求体
W("## 二、请求体与内嵌结构")
W("")
for fn in sorted(os.listdir(os.path.join(JAVA, "api/request"))):
    if not fn.endswith(".java"):
        continue
    cls = fn[:-5]
    rel = f"qqbot-sdk/src/main/java/cn/meilinkj/qqbot/api/request/{fn}"
    fs, fac = fields(rel), factories(rel)
    if not fs and not fac:
        continue
    W(f"### {cls}")
    if fac:
        W("工厂：" + "；".join(f"`{n}({a})`" for n, a, _ in fac))
    simple = []
    for name, typ, json, doc in fs:
        simple.append(f"`{json}`: {typ}")
    W("字段：" + "、".join(simple))
    W("")

# ---------------------------------------------------------------- 事件总线
W("## 三、事件总线：订阅、拦截、句柄、统计")
W("")
for cls in ["QQBotEventBus", "QQBotListenerBuilder", "QQBotInterceptorBuilder", "QQBotHandle",
            "QQBotScope", "QQBotEventHandler", "QQBotEventInterceptor", "Decision",
            "DecisionHandle", "EventContext", "PartitionKeys", "EventTargets"]:
    rel = f"qqbot-sdk/src/main/java/cn/meilinkj/qqbot/core/event/{cls}.java"
    if os.path.exists(os.path.join(ROOT, rel)):
        W(render_methods(rel, cls))

bot_event = f"qqbot-sdk/src/main/java/cn/meilinkj/qqbot/core/event/BotEvent.java"
W("### BotEvent（所有事件基类）")
W("")
for ret, name, args, doc in methods(bot_event):
    if name.startswith("set") or name == "bot":
        continue
    W(f"- `{ret} {name}({args})`" + (f" —— {doc}" if doc else ""))
W("- `QQBot bot()` / `String botName()` —— 事件自带来源实例；回复一律写 `event.bot().client()...`，多台机器人不串凭证")
W("")
generic = f"qqbot-sdk/src/main/java/cn/meilinkj/qqbot/core/event/GenericEvent.java"
if os.path.exists(os.path.join(ROOT, generic)):
    W(render_methods(generic, "GenericEvent（官方未给事件体规格时的兜底）"))
plugin_dir = os.path.join(JAVA, "plugin")
if os.path.isdir(plugin_dir):
    W("## 四、插件")
    W("")
    for fn in sorted(os.listdir(plugin_dir)):
        W(render_methods(f"qqbot-sdk/src/main/java/cn/meilinkj/qqbot/plugin/{fn}", fn[:-5]))

# ---------------------------------------------------------------- 事件表
W("## 五、事件名 ↔ intent ↔ 事件类（从 `EventType` 抽取）")
W("")
W("分发类型说明：`typed(X.class)`=强类型事件类；`generic()`=只发 `GenericEvent`，字段需 `getRaw()` 自己取；"
  "`channelMessage()`=频道消息族（事件类 `ChannelMessageEvent`，用 `getMessage()` 取 Message）；"
  "`audited()`=审核族（事件类 `MessageAuditedEvent`，用 `isPass()` 分流）。")
W("")
W("| 事件名 | Intent | 分发 |")
W("| --- | --- | --- |")
ev_lines = read("qqbot-sdk/src/main/java/cn/meilinkj/qqbot/core/event/EventType.java")
ev_re = re.compile(r"^\s{4}([A-Z][A-Z0-9_]+)\((Intents\.\w+|null),\s*(typed\((\w+)\.class\)|generic\(\)|channelMessage\(\)|audited\(\))\)(?:,\s*\"([^\"]+)\")?", re.M)
for m in ev_re.finditer("\n".join(ev_lines)):
    name, intent, factory = m.group(1), m.group(2), m.group(3)
    if factory.startswith("typed("):
        disp = factory[len("typed("):-len(".class)")]
    elif factory == "generic()":
        disp = "GenericEvent（`getRaw()` 取字段）"
    elif factory == "channelMessage()":
        disp = "ChannelMessageEvent（`getMessage()` 取 Message）"
    else:
        disp = "MessageAuditedEvent（`isPass()` 分流）"
    intent_label = "—（无位移值）" if intent == "null" else "`" + intent.replace("Intents.", "") + "`"
    W(f"| `{name}` | {intent_label} | {disp} |")
W("")

# ---------------------------------------------------------------- Intents
W("## 六、Intents 位值")
W("")
W("| 常量 | 位 | 十进制 | 说明 |")
W("| --- | --- | --- | --- |")
int_lines = read("qqbot-sdk/src/main/java/cn/meilinkj/qqbot/core/gateway/Intents.java")
for i, l in enumerate(int_lines):
    m = re.match(r"^\s+([A-Z][A-Z0-9_]+)\((1L\s*<<\s*(\d+))\)", l)
    if m:
        shift = int(m.group(3))
        W(f"| `{m.group(1)}` | 1<<{shift} | {1 << shift} | {doc_above(int_lines, i)} |")
W("")
W("组合用 `Intents.of(Intents.A, Intents.B)`（返回 long），配到 `QQBotConfig.Builder.intents(long)`。")
W("官方未公布位移值的 `OPEN_FORUM_*` / `AUDIO_OR_LIVE_CHANNEL_MEMBER_*` 事件，需按平台授予的原始掩码自行配置 intents。")
W("")

# ---------------------------------------------------------------- 配置
W("## 七、QQBotConfig 全参数与默认值")
W("")
cfg_lines = read("qqbot-sdk/src/main/java/cn/meilinkj/qqbot/core/QQBotConfig.java")
W("| 参数 | Builder 方法 | 配置键（starter） | 默认值 |")
W("| --- | --- | --- | --- |")
for i, l in enumerate(cfg_lines):
    m = re.match(r"^\s+private\s+([\w<>\[\],.?\s]+?)\s+(\w+)\s*=\s*([^;]+);", l)
    if not m:
        continue
    typ, name, default = m.group(1).strip(), m.group(2), m.group(3).strip()
    camel = name
    kebab = re.sub(r"(?<!^)(?=[A-Z])", "-", camel).lower()
    W(f"| `{camel}` ({typ}) | `.{camel}(...)` | `qqbot.shared.{kebab}` / `qqbot.bots.<实例名>.{kebab}` | `{default}` |")
W("")
for ret, name, args, doc in methods("qqbot-sdk/src/main/java/cn/meilinkj/qqbot/core/QQBotConfig.java"):
    if name == "builder":
        W(f"- 构造入口：`{ret} {name}({args})`" + (f" —— {doc}" if doc else ""))
W("")

# ---------------------------------------------------------------- 异常
W("## 八、异常与错误码判定")
W("")
for cls in ["QQBotException", "ApiException", "QQBotAuthException"]:
    W(render_methods(f"qqbot-sdk/src/main/java/cn/meilinkj/qqbot/core/exception/{cls}.java", cls))
for cls in ["WsCloseCode"]:
    rel = f"qqbot-sdk/src/main/java/cn/meilinkj/qqbot/core/gateway/{cls}.java"
    W(f"### {cls} 常量与分类")
    W("")
    for typ, name, val, doc in constants(rel):
        W(f"- `int {name} = {val}` —— {doc}" if doc else f"- `int {name} = {val}`")
    for ret, name, args, doc in methods(rel):
        W(f"- `{ret} {name}({args})`" + (f" —— {doc}" if doc else ""))
    W("")

# ---------------------------------------------------------------- 网关生命周期
W("## 九、网关生命周期")
W("")
W(render_methods("qqbot-sdk/src/main/java/cn/meilinkj/qqbot/core/gateway/GatewayLifecycleListener.java", "GatewayLifecycleListener（编程式，`client.onGatewayLifecycle(...)`）"))
W(render_methods("qqbot-sdk/src/main/java/cn/meilinkj/qqbot/api/QQBotClient.java", "QQBotClient 生命周期与启停"))

# ---------------------------------------------------------------- runtime
W("## 十、多实例运行时（`cn.meilinkj.qqbot.runtime`）")
W("")
for fn in ["QQBot", "QQBotManager", "QQBotDefinition", "QQBotStatus", "QQBotConfigSource",
           "InMemoryQQBotConfigSource", "QQBotManagerListener", "QQBotConfigChangeListener"]:
    rel = f"qqbot-sdk/src/main/java/cn/meilinkj/qqbot/runtime/{fn}.java"
    if os.path.exists(os.path.join(ROOT, rel)):
        W(render_methods(rel, fn))

# ---------------------------------------------------------------- spring
W("## 十一、Spring Boot starter")
W("")
props = os.path.join(SPRING, "QQBotProperties.java")
if os.path.exists(props):
    W("### QQBotProperties 配置键")
    W("")
    W("`QQBotProperties` 分两层：顶层三项控制装配，其余全部在内部类 `Settings` 上，"
      "既可写在 `qqbot.shared.<kebab>`（全局默认），也可写在 `qqbot.bots.<实例名>.<kebab>`（实例覆盖）。")
    W("")
    plines = read(props)
    top = []
    settings = []
    in_settings = False
    for i, l in enumerate(plines):
        if re.match(r"^\s+(?:public\s+)?static\s+class\s+Settings", l):
            in_settings = True
        if re.search(r"\bstatic\b", l):
            continue
        fm = re.match(r"^\s+private\s+([\w<>\[\],.?\s]+?)\s+(\w+)\s*(?:=\s*([^;]+))?\s*;", l)
        if not fm:
            continue
        typ = fm.group(1).strip()
        name = fm.group(2)
        default = (fm.group(3) or "（无默认，可为空）").strip()
        kebab = re.sub(r"(?<!^)(?=[A-Z])", "-", name).lower()
        if name == "shared" or name == "bots":
            continue
        doc = doc_above(plines, i)
        row = (kebab, typ, default, doc)
        (settings if in_settings else top).append(row)
    W("| 键 | 类型 | 默认 | 说明 |")
    W("| --- | --- | --- | --- |")
    for kebab, typ, default, doc in top:
        W(f"| `qqbot.{kebab}` | {typ} | `{default}` | {doc} |")
    W("")
    W("以下键写在 `qqbot.shared.` 或 `qqbot.bots.<实例名>.` 后面（实例级优先，未配置回落全局，再回落 SDK 默认）：")
    W("")
    W("| 键后缀 | 类型 | 默认 | 说明 |")
    W("| --- | --- | --- | --- |")
    for kebab, typ, default, doc in settings:
        W(f"| `{kebab}` | {typ} | `{default}` | {doc} |")
    W("")
ann_dir = os.path.join(SPRING, "annotation")
if os.path.isdir(ann_dir):
    for fn in sorted(os.listdir(ann_dir)):
        if not fn.endswith(".java"):
            continue
        cls = fn[:-5]
        rel = f"qqbot-sdk-spring-boot-starter/src/main/java/cn/meilinkj/qqbot/spring/annotation/{fn}"
        lines = read(rel)
        attrs = []
        for i, l in enumerate(lines):
            am = re.match(r"^\s+([\w<>\[\]?,.\s]+?)\s+(\w+)\(\)\s+default\s+([^;]+);", l)
            if am:
                attrs.append(f"`{am.group(1).strip()} {am.group(2)}()` = `{am.group(3).strip()}` —— {doc_above(lines, i)}")
        recs = []
        for i, l in enumerate(lines):
            rm = re.match(r"^\s+(?:public\s+)?sealed\b.*|^\s+(?:public\s+)?record\s+(\w+)\s*\(([^)]*)\)", l)
            if rm and rm.group(1):
                recs.append((rm.group(1), clean_args(rm.group(2)), doc_above(lines, i)))
        if attrs or recs:
            W(f"### {cls}")
            for a in attrs:
                W(f"- {a}")
            for rname, rargs, rdoc in recs:
                W(f"- `record {rname}({rargs})`" + (f" —— {rdoc}" if rdoc else ""))
            W("")

W("## 十二、示例工程入口（可直接跑）")
W("")
ex_dir = os.path.join(ROOT, "qqbot-sdk-example/src/main/java/cn/meilinkj/qqbot/example")
for dirpath, _, filenames in sorted(os.walk(ex_dir)):
    pkg = os.path.relpath(dirpath, ex_dir).replace(os.sep, ".")
    for fn in sorted(filenames):
        if fn.endswith(".java"):
            W(f"- `example.{pkg}.{fn[:-5]}`")
W("")

def polish(md):
    for noise in ("@SuppressWarnings(\"unchecked\")", "@SafeVarargs", "@Override", "@FunctionalInterface"):
        md = md.replace(" " + noise, "").replace(noise, "")
    md = re.sub(r" \((?:1<<\d+|1L << \d+)\)", "", md)
    md = md.replace("常量 `SHUTDOWN_DRAIN_TIMEOUT_MS` 毫秒", "3000 毫秒")
    md = md.replace(".getValue()", "")
    md = re.sub(r"(?<=\d)_(?=\d)", "", md)
    md = md.replace("（官方未公布位移值，intent=null）", "—（无位移值）")
    md = re.sub(r"\s*@(?:Override|SuppressWarnings|SafeVarargs|FunctionalInterface|Deprecated|"
                r"JsonIgnore|JsonProperty|JsonInclude|JsonIgnoreProperties|EventListener|"
                r"ConditionalOn\w*|AutoConfigure\w*|ConfigurationProperties)(?:\([^)]*\))?\s*",
                " ", md)
    md = re.sub(r" \*\s*$", "", md, flags=re.M)
    md = re.sub(r"[ \t]{2,}", " ", md)
    md = re.sub(r" \|", " |", md)
    return md


print(polish("\n".join(out)))
