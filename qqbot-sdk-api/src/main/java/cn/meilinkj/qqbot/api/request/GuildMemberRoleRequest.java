package cn.meilinkj.qqbot.api.request;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 创建/删除频道身份组成员请求体（PUT/DELETE /guilds/{guild_id}/members/{user_id}/roles/{role_id}，成功 204）。
 * channel 非必填，仅当身份组是「5-子频道管理员」时需要，且只填充子频道 id 字段。
 * 见 <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/role-group/put_guild_member_role.html">创建频道身份组成员</a>
 */
public class GuildMemberRoleRequest {

    /** 子频道引用，官方要求只填充 id 字段的 Channel 对象 */
    @JsonProperty("channel")
    private ChannelRef channel;

    /** 指定子频道（身份组 5-子频道管理员 时必填）。 */
    public static GuildMemberRoleRequest ofChannel(String channelId) {
        GuildMemberRoleRequest request = new GuildMemberRoleRequest();
        request.channel = new ChannelRef(channelId);
        return request;
    }

    public ChannelRef getChannel() {
        return channel;
    }

    public GuildMemberRoleRequest setChannel(ChannelRef channel) {
        this.channel = channel;
        return this;
    }

    /** Channel 对象的最小引用：仅 id 字段，序列化后为 {"channel":{"id":"..."}}。 */
    public static class ChannelRef {

        /** 子频道 ID */
        @JsonProperty("id")
        private String id;

        public ChannelRef() {
        }

        public ChannelRef(String id) {
            this.id = id;
        }

        public String getId() {
            return id;
        }

        public ChannelRef setId(String id) {
            this.id = id;
            return this;
        }
    }
}
