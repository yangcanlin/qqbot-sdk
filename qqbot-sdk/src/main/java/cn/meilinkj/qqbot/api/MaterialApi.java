package cn.meilinkj.qqbot.api;

import cn.meilinkj.qqbot.api.request.MaterialCompleteRequest;
import cn.meilinkj.qqbot.api.request.MaterialPrepareRequest;
import cn.meilinkj.qqbot.api.response.MaterialCompleteResponse;
import cn.meilinkj.qqbot.api.response.MaterialImageListResponse;
import cn.meilinkj.qqbot.api.response.MaterialPrepareResponse;
import cn.meilinkj.qqbot.api.support.MediaUploader;
import cn.meilinkj.qqbot.core.exception.QQBotException;
import cn.meilinkj.qqbot.core.http.HttpApiClient;

import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;

/**
 * 素材管理接口，对齐官方「服务端接口/消息收发/消息类型/素材管理」全部 4 个端点。
 *
 * <p>用途：把 Markdown 消息需要的图片预先上传到平台，换取 {@code qqbot-media://} 引用，
 * 使图片不依赖外网资源；图片在滑动有效期内可反复引用，发送时由平台自动转存。
 * 官方限制：单张 ≤10MB、仅 png/jpeg/gif/webp 且扩展名须与 content_type 一致、
 * 单机器人默认上限 100 张（超限 40035007，可删除释放）、上传任务 4 小时有效。</p>
 *
 * <ul>
 *   <li>申请图片上传：POST /v2/media-images/prepare</li>
 *   <li>直传图片二进制：PUT &lt;presigned_url&gt;（Content-Type 必须与 prepare 声明完全一致，否则 COS 403）</li>
 *   <li>完成图片上传：POST /v2/media-images/complete（携带直传返回的 ETag 作为 md5）</li>
 *   <li>查询有效图片：GET /v2/media-images?cursor=</li>
 *   <li>删除图片：DELETE /v2/media-images/{image_id}/delete（响应为空 JSON 对象）</li>
 * </ul>
 *
 * 见 <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/message/material-management.html">素材管理</a>
 */
public class MaterialApi {

    private static final String BASE_PATH = "/v2/media-images";

    /** 官方限制：单张图片不超过 10MB */
    public static final long IMAGE_SIZE_LIMIT = 10L * 1024 * 1024;

    /** 官方引用链接前缀，与机器人绑定，其他机器人引用返回 40035010 */
    public static final String MEDIA_URL_PREFIX = "qqbot-media://";

    private final HttpApiClient http;

    public MaterialApi(HttpApiClient http) {
        this.http = http;
    }

    /**
     * 官方：POST /v2/media-images/prepare（申请图片上传）。
     * file_name / file_size / content_type / md5 / sha1 官方均为必填。
     */
    public MaterialPrepareResponse prepare(MaterialPrepareRequest request) {
        Objects.requireNonNull(request, "request 不能为空");
        return http.post(BASE_PATH + "/prepare", request, MaterialPrepareResponse.class);
    }

    /** 官方：POST /v2/media-images/prepare（申请图片上传）异步版。 */
    public CompletableFuture<MaterialPrepareResponse> prepareAsync(MaterialPrepareRequest request) {
        return CompletableFuture.supplyAsync(() -> prepare(request));
    }

    /**
     * 官方：PUT &lt;presigned_url&gt;（直传图片二进制），不带鉴权头。
     *
     * @return COS 响应头 ETag（去掉引号后的文件 MD5），作为 complete 的 md5 入参
     */
    public String putImage(String presignedUrl, byte[] data, String contentType) {
        Objects.requireNonNull(data, "data 不能为空");
        return http.putBinaryForEtag(requireNotBlank(presignedUrl, "presignedUrl"), data,
                requireNotBlank(contentType, "contentType"));
    }

    /** 官方：PUT &lt;presigned_url&gt;（直传图片二进制）异步版。 */
    public CompletableFuture<String> putImageAsync(String presignedUrl, byte[] data, String contentType) {
        return CompletableFuture.supplyAsync(() -> putImage(presignedUrl, data, contentType));
    }

    /**
     * 官方：POST /v2/media-images/complete（完成图片上传）。
     *
     * @param md5 直传阶段 COS 返回的 ETag；服务端与 COS 对象实际 ETag 比对，不一致返回 40035003
     */
    public MaterialCompleteResponse complete(String uploadId, String md5) {
        return http.post(BASE_PATH + "/complete",
                new MaterialCompleteRequest(requireNotBlank(uploadId, "uploadId"),
                        requireNotBlank(md5, "md5")), MaterialCompleteResponse.class);
    }

    /** 官方：POST /v2/media-images/complete（完成图片上传）异步版。 */
    public CompletableFuture<MaterialCompleteResponse> completeAsync(String uploadId, String md5) {
        return CompletableFuture.supplyAsync(() -> complete(uploadId, md5));
    }

    /**
     * 官方：GET /v2/media-images?cursor=（查询有效图片），按上传时间倒序。
     *
     * @param cursor 上一页返回的 next_cursor；首页传 null 表示不带该 Query
     */
    public MaterialImageListResponse listImages(String cursor) {
        String path = cursor == null || cursor.isEmpty() ? BASE_PATH : BASE_PATH + "?cursor=" + cursor;
        return http.get(path, MaterialImageListResponse.class);
    }

    /** 官方：GET /v2/media-images（查询有效图片首页）重载。 */
    public MaterialImageListResponse listImages() {
        return listImages(null);
    }

    /** 官方：GET /v2/media-images?cursor=（查询有效图片）异步版。 */
    public CompletableFuture<MaterialImageListResponse> listImagesAsync(String cursor) {
        return CompletableFuture.supplyAsync(() -> listImages(cursor));
    }

    /** 官方：GET /v2/media-images（查询有效图片首页）异步版。 */
    public CompletableFuture<MaterialImageListResponse> listImagesAsync() {
        return listImagesAsync(null);
    }

    /**
     * 官方：DELETE /v2/media-images/{image_id}/delete（删除图片），释放数量配额。
     * 删除后引用链接立即失效（40035009），已发送消息不受影响；不存在的 image_id 返回 40035008。
     */
    public void deleteImage(String imageId) {
        http.delete(BASE_PATH + "/" + requireNotBlank(imageId, "imageId") + "/delete");
    }

    /** 官方：DELETE /v2/media-images/{image_id}/delete（删除图片）异步版。 */
    public CompletableFuture<Void> deleteImageAsync(String imageId) {
        return http.deleteAsync(BASE_PATH + "/" + requireNotBlank(imageId, "imageId") + "/delete");
    }

    /**
     * 三步编排：prepare → PUT 直传 → complete，一次完成上传并拿到 Markdown 引用链接。
     * 本地按官方口径计算 md5/sha1 与校验 10MB 上限，content_type 由文件名扩展名推出。
     *
     * @param fileName 含扩展名的文件名（png/jpeg/jpg/gif/webp）
     * @param data     图片二进制
     */
    public MaterialCompleteResponse uploadImage(String fileName, byte[] data) {
        Objects.requireNonNull(data, "data 不能为空");
        if (data.length == 0) {
            throw new QQBotException("图片内容不能为空");
        }
        if (data.length > IMAGE_SIZE_LIMIT) {
            throw new QQBotException("图片超过官方 10MB 上限: " + data.length);
        }
        String name = requireNotBlank(fileName, "fileName");
        String contentType = contentTypeOf(name);

        MaterialPrepareResponse prepare = prepare(new MaterialPrepareRequest()
                .setFileName(name)
                .setFileSize((long) data.length)
                .setContentType(contentType)
                .setMd5(MediaUploader.md5Hex(data))
                .setSha1(MediaUploader.sha1Hex(data)));
        if (prepare == null || prepare.getUploadId() == null || prepare.getPresignedUrl() == null) {
            throw new QQBotException("素材上传申请响应缺少 upload_id/presigned_url");
        }
        String etag = putImage(prepare.getPresignedUrl(), data, contentType);
        MaterialCompleteResponse complete = complete(prepare.getUploadId(), etag);
        if (complete == null || complete.getUrl() == null) {
            throw new QQBotException("素材上传完成响应缺少 url");
        }
        return complete;
    }

    /** 三步编排（prepare → PUT 直传 → complete）异步版。 */
    public CompletableFuture<MaterialCompleteResponse> uploadImageAsync(String fileName, byte[] data) {
        return CompletableFuture.supplyAsync(() -> uploadImage(fileName, data));
    }

    /**
     * 拼 Markdown 图片引用：官方语法 {@code ![说明 #宽px #高px](url)}，宽高可选，
     * url 既可填 {@code qqbot-media://image/v1/<token>} 也可填公网图片地址（官方支持混用）。
     */
    public static String markdownImage(String description, Integer widthPx, Integer heightPx, String url) {
        StringBuilder alt = new StringBuilder(description == null ? "" : description);
        if (widthPx != null) {
            alt.append(" #").append(widthPx).append("px");
        }
        if (heightPx != null) {
            alt.append(" #").append(heightPx).append("px");
        }
        return "![" + alt + "](" + requireNotBlank(url, "url") + ")";
    }

    /** 按官方支持格式由扩展名推出 content_type，扩展名与声明不一致平台返回 40035001。 */
    public static String contentTypeOf(String fileName) {
        String name = requireNotBlank(fileName, "fileName").toLowerCase(Locale.ROOT);
        int dot = name.lastIndexOf('.');
        String ext = dot < 0 ? "" : name.substring(dot + 1);
        switch (ext) {
            case "png":
                return MaterialPrepareRequest.CONTENT_TYPE_PNG;
            case "jpg":
            case "jpeg":
                return MaterialPrepareRequest.CONTENT_TYPE_JPEG;
            case "gif":
                return MaterialPrepareRequest.CONTENT_TYPE_GIF;
            case "webp":
                return MaterialPrepareRequest.CONTENT_TYPE_WEBP;
            default:
                throw new QQBotException("官方仅支持 png/jpeg/gif/webp 图片格式，当前扩展名: " + ext);
        }
    }

    private static String requireNotBlank(String value, String name) {
        Objects.requireNonNull(value, name + " 不能为空");
        if (value.isBlank()) {
            throw new IllegalArgumentException(name + " 不能为空");
        }
        return value;
    }
}
