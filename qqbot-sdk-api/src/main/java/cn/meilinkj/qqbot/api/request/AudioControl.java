package cn.meilinkj.qqbot.api.request;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 音频控制对象 AudioControl，作为「音频控制」接口的请求体。
 * 见 <a href="https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/content/audio/model.html">音频模型</a>
 *
 * <p>重要：官方 api-v2 的 AudioControl <b>没有 control_type 字段</b>（那是旧版 v1 叫法），
 * 控制动作由 {@code status} 表达：0=开始播放、1=暂停、2=继续、3=停止；
 * {@code audioUrl}/{@code text} 仅在 status=0（开始）时传，其他操作不传。</p>
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class AudioControl {

    /** 播放状态：开始播放操作 */
    public static final int STATUS_START = 0;
    /** 播放状态：暂停播放操作 */
    public static final int STATUS_PAUSE = 1;
    /** 播放状态：继续播放操作 */
    public static final int STATUS_RESUME = 2;
    /** 播放状态：停止播放操作 */
    public static final int STATUS_STOP = 3;

    /** 音频数据的 url，status 为 0 时传 */
    @JsonProperty("audio_url")
    private String audioUrl;

    /** 状态文本（比如：简单爱-周杰伦），可选，status 为 0 时传，其他操作不传 */
    @JsonProperty("text")
    private String text;

    /** 播放状态，取值见 STATUS_* 常量（0 开始 / 1 暂停 / 2 继续 / 3 停止） */
    @JsonProperty("status")
    private Integer status;

    /** 开始播放：status=0，携带 audioUrl 与可选状态文本 */
    public static AudioControl play(String audioUrl, String text) {
        return new AudioControl().setAudioUrl(audioUrl).setText(text).setStatus(STATUS_START);
    }

    /** 暂停播放：status=1，官方约定不传 audioUrl/text */
    public static AudioControl pause() {
        return new AudioControl().setStatus(STATUS_PAUSE);
    }

    /** 继续播放：status=2，官方约定不传 audioUrl/text */
    public static AudioControl resume() {
        return new AudioControl().setStatus(STATUS_RESUME);
    }

    /** 停止播放：status=3，官方约定不传 audioUrl/text */
    public static AudioControl stop() {
        return new AudioControl().setStatus(STATUS_STOP);
    }

    public String getAudioUrl() {
        return audioUrl;
    }

    public AudioControl setAudioUrl(String audioUrl) {
        this.audioUrl = audioUrl;
        return this;
    }

    public String getText() {
        return text;
    }

    public AudioControl setText(String text) {
        this.text = text;
        return this;
    }

    public Integer getStatus() {
        return status;
    }

    public AudioControl setStatus(Integer status) {
        this.status = status;
        return this;
    }
}
