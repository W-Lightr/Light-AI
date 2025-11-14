package cn.lightr.ai.core.message;

import com.fasterxml.jackson.annotation.JsonValue;

/**
 * @author Lightr
 * 附件类型枚举
 */
public enum AttachmentType {
    IMAGE("image"),
    FILE("file"),
    AUDIO("audio"),
    VIDEO("video");

    private final String value;

    AttachmentType(String value) {
        this.value = value;
    }

    @JsonValue
    public String getValue() {
        return value;
    }
}
