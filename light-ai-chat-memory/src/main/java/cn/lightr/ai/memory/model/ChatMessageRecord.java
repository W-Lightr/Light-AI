package cn.lightr.ai.memory.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 聊天消息记录，包含思考内容
 * 用于存储层存储完整的消息信息
 *
 * @author Lightr
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChatMessageRecord {

    /**
     * 消息ID
     */
    private Long id;

    /**
     * 会话ID
     */
    private String conversationId;

    /**
     * 消息内容
     */
    private String content;

    /**
     * 消息类型 (user/assistant/system)
     */
    private String type;

    /**
     * 思考内容（仅 assistant 消息可能有）
     */
    private String thinking;
}