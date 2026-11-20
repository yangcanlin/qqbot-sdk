package cn.meilinkj.qqbot.api.response;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * 素材管理「查询有效图片」GET /v2/media-images?cursor= 的响应体。
 * 见 <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/message/material-management.html#查询有效图片">素材管理-查询有效图片</a>
 *
 * <p>按上传时间倒序返回；首页不传 cursor，翻页使用上一页返回的 next_cursor，为空表示已到末页。</p>
 */
public class MaterialImageListResponse {

    @JsonProperty("images")
    private List<MaterialImage> images;

    /** 下一页游标，为空表示末页 */
    @JsonProperty("next_cursor")
    private String nextCursor;

    /** 当前有效图片总数（与数量上限 100 张同一口径），uint64 */
    @JsonProperty("total")
    private Long total;

    public List<MaterialImage> getImages() {
        return images;
    }

    public String getNextCursor() {
        return nextCursor;
    }

    public Long getTotal() {
        return total;
    }
}
