package cn.lightr.ai.core.util;

import cn.lightr.ai.core.message.ChatMessage;

/**
 * ChatMessage 工具类
 * 提供 ChatMessage 相关的实用方法
 *
 * @author Lightr
 */
public class ChatMessageUtil {

    private ChatMessageUtil() {
        // 工具类，禁止实例化
    }

    /**
     * 从 ChatMessage 中提取内容
     * 从 OpenAI 格式的响应中提取 choices[0].message.content
     *
     * @param chatMessage ChatMessage 响应对象
     * @return 提取的内容，如果没有则返回 null
     */
    public static String extractContent(ChatMessage chatMessage) {
        if (chatMessage == null) {
            return null;
        }
        if (chatMessage.getChoices() != null && !chatMessage.getChoices().isEmpty()) {
            ChatMessage.Choice firstChoice = chatMessage.getChoices().get(0);
            if (firstChoice != null && firstChoice.getMessage() != null) {
                return firstChoice.getMessage().getContent();
            }
        }
        return null;
    }

    /**
     * 从 ChatMessage 中提取推理内容
     * 从 OpenAI 格式的响应中提取 choices[0].message.reasoning_content
     *
     * @param chatMessage ChatMessage 响应对象
     * @return 提取的推理内容，如果没有则返回 null
     */
    public static String extractReasoning(ChatMessage chatMessage) {
        if (chatMessage == null) {
            return null;
        }
        if (chatMessage.getChoices() != null && !chatMessage.getChoices().isEmpty()) {
            ChatMessage.Choice firstChoice = chatMessage.getChoices().get(0);
            if (firstChoice != null && firstChoice.getMessage() != null) {
                return firstChoice.getMessage().getReasoningContent();
            }
        }
        return null;
    }

    /**
     * 从 ChatMessage 中提取角色
     * 从 OpenAI 格式的响应中提取 choices[0].message.role
     *
     * @param chatMessage ChatMessage 响应对象
     * @return 提取的角色，如果没有则返回 null
     */
    public static String extractRole(ChatMessage chatMessage) {
        if (chatMessage == null) {
            return null;
        }
        if (chatMessage.getChoices() != null && !chatMessage.getChoices().isEmpty()) {
            ChatMessage.Choice firstChoice = chatMessage.getChoices().get(0);
            if (firstChoice != null && firstChoice.getMessage() != null) {
                return firstChoice.getMessage().getRole();
            }
        }
        return null;
    }

    /**
     * 从 ChatMessage 中提取完成原因
     * 从 OpenAI 格式的响应中提取 choices[0].finish_reason
     *
     * @param chatMessage ChatMessage 响应对象
     * @return 提取的完成原因，如果没有则返回 null
     */
    public static String extractFinishReason(ChatMessage chatMessage) {
        if (chatMessage == null) {
            return null;
        }
        if (chatMessage.getChoices() != null && !chatMessage.getChoices().isEmpty()) {
            ChatMessage.Choice firstChoice = chatMessage.getChoices().get(0);
            if (firstChoice != null) {
                return firstChoice.getFinishReason();
            }
        }
        return null;
    }

    /**
     * 检查 ChatMessage 是否有有效内容
     *
     * @param chatMessage ChatMessage 响应对象
     * @return 如果有有效内容返回 true，否则返回 false
     */
    public static boolean hasContent(ChatMessage chatMessage) {
        String content = extractContent(chatMessage);
        return content != null && !content.isEmpty();
    }

    /**
     * 检查 ChatMessage 是否有推理内容
     *
     * @param chatMessage ChatMessage 响应对象
     * @return 如果有推理内容返回 true，否则返回 false
     */
    public static boolean hasReasoning(ChatMessage chatMessage) {
        String reasoning = extractReasoning(chatMessage);
        return reasoning != null && !reasoning.isEmpty();
    }
}
