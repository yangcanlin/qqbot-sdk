package cn.meilinkj.qqbot.api.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import cn.meilinkj.qqbot.core.model.channel.User;

import java.util.List;

/**
 * 消息表情表态的用户列表（cookie 分页响应）。
 * 见 <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/message/trans/emoji.html">表情表态</a>
 *
 * <p>官方返回三个字段：{@code users}（User 对象，会返回 id、username、avatar）、{@code cookie}（拉取下一页的分页参数）、
 * {@code is_end}（是否已拉取完成到最后一页，true 代表完成）。SDK 原样透出三元组供上层续拉。</p>
 */
public class ReactionUsersResult {

    /** 发表该表态的用户列表 */
    @JsonProperty("users")
    private List<User> users;

    /** 分页参数，用于拉取下一页；下次请求原样回传 */
    @JsonProperty("cookie")
    private String cookie;

    /** 是否已拉取完成到最后一页，true 代表完成 */
    @JsonProperty("is_end")
    private Boolean isEnd;

    public List<User> getUsers() {
        return users;
    }

    public String getCookie() {
        return cookie;
    }

    public Boolean getIsEnd() {
        return isEnd;
    }

    /** 官方 is_end=true 代表已到最后一页。 */
    public boolean isEnd() {
        return Boolean.TRUE.equals(isEnd);
    }
}
