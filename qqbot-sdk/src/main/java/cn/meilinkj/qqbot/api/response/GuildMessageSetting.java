package cn.meilinkj.qqbot.api.response;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * 频道消息频率设置详情（官方 MessageSetting 对象）。
 * 见 <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/speak/setting/message_setting.html">获取频道消息频率的设置详情</a>
 *
 * <p>本类建模官方接口页示例响应数据包中的 4 个键；完整字段语义以官方
 * <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/speak/setting/model.html#MessageSetting">MessageSetting 模型页</a>为准，
 * 官方未列出的字段不在此建模。</p>
 */
public class GuildMessageSetting {

    /** 是否禁止创建私信 */
    @JsonProperty("disable_create_dm")
    private Boolean disableCreateDm;

    /** 是否禁止推送消息 */
    @JsonProperty("disable_push_msg")
    private Boolean disablePushMsg;

    /** 允许推送的子频道 id 列表 */
    @JsonProperty("channel_ids")
    private List<String> channelIds;

    /** 单个子频道推送上限 */
    @JsonProperty("channel_push_max_num")
    private Integer channelPushMaxNum;

    public Boolean getDisableCreateDm() {
        return disableCreateDm;
    }

    public Boolean getDisablePushMsg() {
        return disablePushMsg;
    }

    public List<String> getChannelIds() {
        return channelIds;
    }

    public Integer getChannelPushMaxNum() {
        return channelPushMaxNum;
    }
}
