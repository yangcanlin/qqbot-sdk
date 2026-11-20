package cn.meilinkj.qqbot.api;

import cn.meilinkj.qqbot.api.request.MaterialPrepareRequest;
import cn.meilinkj.qqbot.api.response.MaterialCompleteResponse;
import cn.meilinkj.qqbot.api.response.MaterialImageListResponse;
import cn.meilinkj.qqbot.api.response.MaterialPrepareResponse;
import cn.meilinkj.qqbot.core.QQBotConfig;
import cn.meilinkj.qqbot.core.auth.AccessTokenManager;
import cn.meilinkj.qqbot.core.exception.QQBotException;
import cn.meilinkj.qqbot.core.http.HttpApiClient;
import cn.meilinkj.qqbot.core.util.JsonUtil;
import com.fasterxml.jackson.databind.JsonNode;
import okhttp3.OkHttpClient;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 素材管理 4 端点的路径、请求体、ETag 直传与三步编排测试。
 */
class MaterialApiTest {

    /** 官方示例中的 ETag/MD5 形态（32 位十六进制）；正文为 "abc"，本地摘要与 COS 返回的 ETag 故意取不同值 */
    private static final String FILE_MD5 = "e10adc3949ba59abbe56e057f20f883e";
    private static final String MD5_OF_ABC = "900150983cd24fb0d6963f7d28e17f72";
    private static final String SHA1_OF_ABC = "a9993e364706816aba3e25717850c26c9cd0d89d";

    private MockWebServer server;
    private HttpApiClient http;
    private MaterialApi api;

    @BeforeEach
    void setUp() throws IOException {
        server = new MockWebServer();
        server.start();
        QQBotConfig config = QQBotConfig.builder("app-id", "app-secret")
                .baseUrl(server.url("/").toString().replaceAll("/$", ""))
                .requestsPerSecond(1000)
                .maxRetries(0)
                .build();
        OkHttpClient client = new OkHttpClient();
        http = new HttpApiClient(config, new AccessTokenManager(config, client), client);
        api = new MaterialApi(http);
    }

    /**
     * MockWebServer 按入队顺序应答、不区分路径，因此只有会走鉴权的用例需要预置 token 响应；
     * presigned_url 直传用例不取 token，预置会把响应错位到 PUT 上。
     */
    private void enqueueToken() {
        server.enqueue(new MockResponse().setBody("{\"access_token\":\"T1\",\"expires_in\":\"7200\"}"));
    }

    @AfterEach
    void tearDown() throws IOException {
        http.shutdown();
        server.shutdown();
    }

    @Test
    void prepareSendsFiveRequiredFields() throws Exception {
        enqueueToken();
        server.enqueue(new MockResponse().setBody(
                "{\"upload_id\":\"upload_1_2\",\"presigned_url\":\"https://cos/put\",\"expires_in\":3600}"));
        MaterialPrepareResponse prepare = api.prepare(new MaterialPrepareRequest()
                .setFileName("kline.png")
                .setFileSize(40156L)
                .setContentType(MaterialPrepareRequest.CONTENT_TYPE_PNG)
                .setMd5(FILE_MD5)
                .setSha1("d5c5d9b5b3d5d9e0a1b2c3d4e5f60718293a4b5c"));
        server.takeRequest();
        RecordedRequest request = server.takeRequest();
        assertEquals("POST", request.getMethod());
        assertEquals("/v2/media-images/prepare", request.getPath());
        JsonNode body = JsonUtil.tree(request.getBody().readUtf8());
        assertEquals("kline.png", body.get("file_name").asText());
        assertEquals(40156, body.get("file_size").asLong());
        assertEquals("image/png", body.get("content_type").asText());
        assertEquals(FILE_MD5, body.get("md5").asText());
        assertEquals("d5c5d9b5b3d5d9e0a1b2c3d4e5f60718293a4b5c", body.get("sha1").asText());
        assertEquals("upload_1_2", prepare.getUploadId());
        assertEquals("https://cos/put", prepare.getPresignedUrl());
        assertEquals(3600L, prepare.getExpiresIn().longValue());
    }

    @Test
    void putImageUsesDeclaredContentTypeAndReturnsStrippedEtag() throws Exception {
        server.enqueue(new MockResponse().setHeader("ETag", "\"" + FILE_MD5 + "\""));
        String etag = http.putBinaryForEtag(server.url("/cos/put").toString(),
                "abc".getBytes(StandardCharsets.UTF_8), "image/png");
        RecordedRequest request = server.takeRequest();
        assertEquals("PUT", request.getMethod());
        assertEquals("/cos/put", request.getPath());
        assertEquals("image/png", request.getHeader("Content-Type"));
        // 预签名直传不带平台鉴权头
        assertTrue(request.getHeader("Authorization") == null);
        assertEquals(FILE_MD5, etag);
    }

    @Test
    void putImageFailsWithoutEtagHeader() {
        server.enqueue(new MockResponse().setResponseCode(200));
        assertThrows(QQBotException.class, () -> http.putBinaryForEtag(
                server.url("/cos/put").toString(), "abc".getBytes(StandardCharsets.UTF_8), "image/png"));
    }

    @Test
    void putImagePropagatesCos403() {
        server.enqueue(new MockResponse().setResponseCode(403).setBody("<Error>SignatureDoesNotMatch</Error>"));
        QQBotException e = assertThrows(QQBotException.class, () -> http.putBinaryForEtag(
                server.url("/cos/put").toString(), "abc".getBytes(StandardCharsets.UTF_8), "image/jpeg"));
        assertTrue(e.getMessage().contains("403"));
    }

    @Test
    void completeSendsUploadIdAndEtagMd5() throws Exception {
        enqueueToken();
        server.enqueue(new MockResponse().setBody(
                "{\"image_id\":\"102083127_3f9a\",\"url\":\"qqbot-media://image/v1/abc\",\"ttl\":7776000,"
                        + "\"preview_url\":\"https://cos/preview\"}"));
        MaterialCompleteResponse complete = api.complete("upload_1792051409302628435_772218", FILE_MD5);
        server.takeRequest();
        RecordedRequest request = server.takeRequest();
        assertEquals("POST", request.getMethod());
        assertEquals("/v2/media-images/complete", request.getPath());
        JsonNode body = JsonUtil.tree(request.getBody().readUtf8());
        assertEquals("upload_1792051409302628435_772218", body.get("upload_id").asText());
        assertEquals(FILE_MD5, body.get("md5").asText());
        assertEquals("102083127_3f9a", complete.getImageId());
        assertEquals("qqbot-media://image/v1/abc", complete.getUrl());
        assertEquals(7776000L, complete.getTtl().longValue());
        assertEquals("https://cos/preview", complete.getPreviewUrl());
    }

    @Test
    void listImagesOmitsCursorOnFirstPage() throws Exception {
        enqueueToken();
        server.enqueue(new MockResponse().setBody(
                "{\"images\":[{\"image_id\":\"I1\",\"url\":\"qqbot-media://image/v1/a\",\"file_name\":\"kline.png\","
                        + "\"preview_url\":\"https://cos/p\",\"created_at\":1792051409,\"expires_at\":1792656210}],"
                        + "\"next_cursor\":\"\",\"total\":1}"));
        MaterialImageListResponse first = api.listImages();
        server.takeRequest();
        assertEquals("/v2/media-images", server.takeRequest().getPath());
        assertEquals(1L, first.getTotal().longValue());
        assertEquals("", first.getNextCursor());
        assertEquals("kline.png", first.getImages().get(0).getFileName());
        assertEquals(1792656210L, first.getImages().get(0).getExpiresAt().longValue());

        // token 已缓存，翻页只多发一次 GET，不会再取 token
        server.enqueue(new MockResponse().setBody("{\"images\":[],\"next_cursor\":\"\",\"total\":0}"));
        api.listImages("NEXT");
        assertEquals("/v2/media-images?cursor=NEXT", server.takeRequest().getPath());
    }

    @Test
    void deleteImageUsesTrailingDeleteSegment() throws Exception {
        enqueueToken();
        server.enqueue(new MockResponse().setBody("{}"));
        api.deleteImage("102083127_3f9a1c4b7d2e8065");
        server.takeRequest();
        RecordedRequest request = server.takeRequest();
        assertEquals("DELETE", request.getMethod());
        assertEquals("/v2/media-images/102083127_3f9a1c4b7d2e8065/delete", request.getPath());

        assertThrows(IllegalArgumentException.class, () -> api.deleteImage(" "));
    }

    @Test
    void uploadImageOrchestratesThreeCalls() throws Exception {
        enqueueToken();
        server.enqueue(new MockResponse().setBody("{\"upload_id\":\"U1\",\"presigned_url\":\""
                + server.url("/cos/put").toString() + "\",\"expires_in\":3600}"));
        server.enqueue(new MockResponse().setHeader("ETag", "\"" + FILE_MD5 + "\""));
        server.enqueue(new MockResponse().setBody(
                "{\"image_id\":\"I1\",\"url\":\"qqbot-media://image/v1/token\",\"ttl\":7776000}"));

        byte[] data = "abc".getBytes(StandardCharsets.UTF_8);
        MaterialCompleteResponse result = api.uploadImage("kline.png", data);
        assertEquals("qqbot-media://image/v1/token", result.getUrl());
        assertEquals(MaterialApi.markdownImage("分时K线", 800, 400, result.getUrl()),
                "![分时K线 #800px #400px](qqbot-media://image/v1/token)");

        server.takeRequest();
        RecordedRequest prepare = server.takeRequest();
        JsonNode prepareBody = JsonUtil.tree(prepare.getBody().readUtf8());
        assertEquals("image/png", prepareBody.get("content_type").asText());
        assertEquals(3L, prepareBody.get("file_size").asLong());
        // 官方 prepare 的 md5 是本地内容摘要，complete 的 md5 必须是 COS 返回的 ETag
        assertEquals(MD5_OF_ABC, prepareBody.get("md5").asText());
        assertEquals(SHA1_OF_ABC, prepareBody.get("sha1").asText());
        server.takeRequest();
        RecordedRequest complete = server.takeRequest();
        JsonNode completeBody = JsonUtil.tree(complete.getBody().readUtf8());
        assertEquals("U1", completeBody.get("upload_id").asText());
        assertEquals(FILE_MD5, completeBody.get("md5").asText());
    }

    @Test
    void uploadImageRejectsUnsupportedExtensionAndEmptyBytes() {
        assertThrows(QQBotException.class, () -> api.uploadImage("kline.bmp", new byte[]{1}));
        assertThrows(QQBotException.class, () -> api.uploadImage("kline.png", new byte[0]));
        assertEquals("image/jpeg", MaterialApi.contentTypeOf("A.JPG"));
        assertEquals("image/gif", MaterialApi.contentTypeOf("a.GIF"));
        assertEquals("image/webp", MaterialApi.contentTypeOf("a.webp"));
    }
}
