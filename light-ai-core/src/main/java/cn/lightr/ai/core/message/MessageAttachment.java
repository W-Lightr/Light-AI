package cn.lightr.ai.core.message;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 消息附件类
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MessageAttachment {

    /**
     * 附件类型: image, file, audio, video
     */
    @JsonProperty("type")
    private AttachmentType type;

    /**
     * 附件 URL 或 base64 数据
     */
    @JsonProperty("url")
    private String url;

    /**
     * 附件文件名
     */
    @JsonProperty("filename")
    private String filename;

    /**
     * MIME 类型
     */
    @JsonProperty("mimeType")
    private String mimeType;

    /**
     * 附件大小(字节)
     */
    @JsonProperty("size")
    private Long size;

    /**
     * 附件描述
     */
    @JsonProperty("description")
    private String description;
}
