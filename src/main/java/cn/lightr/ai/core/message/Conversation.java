package cn.lightr.ai.core.message;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * @author Lightr
 * @Description 管理一个完整的对话会话 对话类
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Conversation {

    /**
     * 对话 ID
     */
    @JsonProperty("id")
    private String id;

    /**
     * 对话标题
     */
    @JsonProperty("title")
    private String title;

    /**
     * 使用的 Provider ID
     */
    @JsonProperty("providerId")
    private String providerId;

    /**
     * 使用的模型
     */
    @JsonProperty("model")
    private String model;

    /**
     * 系统提示词
     */
    @JsonProperty("systemPrompt")
    private String systemPrompt;

    /**
     * 消息列表
     */
    @JsonProperty("messages")
    @Builder.Default
    private List<ChatMessage> messages = new ArrayList<>();

    /**
     * 创建时间
     */
    @JsonProperty("createdAt")
    @Builder.Default
    private Instant createdAt = Instant.now();

    /**
     * 更新时间
     */
    @JsonProperty("updatedAt")
    private Instant updatedAt;

    /**
     * 对话元数据
     */
    @JsonProperty("metadata")
    private Map<String, Object> metadata;

    /**
     * 是否已归档
     */
    @JsonProperty("archived")
    @Builder.Default
    private Boolean archived = false;

    /**
     * 是否置顶
     */
    @JsonProperty("pinned")
    @Builder.Default
    private Boolean pinned = false;

    /**
     * 添加消息
     */
    public void addMessage(ChatMessage message) {
        if (messages == null) {
            messages = new ArrayList<>();
        }
        messages.add(message);
        this.updatedAt = Instant.now();
    }

    /**
     * 获取最后一条消息
     */
    public ChatMessage getLastMessage() {
        if (messages == null || messages.isEmpty()) {
            return null;
        }
        return messages.get(messages.size() - 1);
    }

    /**
     * 获取消息数量
     */
    public int getMessageCount() {
        return messages != null ? messages.size() : 0;
    }

    /**
     * 清空消息
     */
    public void clearMessages() {
        if (messages != null) {
            messages.clear();
        }
        this.updatedAt = Instant.now();
    }
}
