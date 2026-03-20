package cn.lightr.ai.memory.util;

import cn.lightr.ai.memory.model.ChatMessageRecord;
import cn.lightr.ai.memory.service.ChatMemoryService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.Message;
import reactor.core.publisher.Mono;

import java.util.List;

/**
 * 聊天内存操作工具类
 * 提供便捷的静态方法供外部调用
 *
 * @author Lightr
 */
@Slf4j
public class ChatMemoryHelper {

    private static ChatMemoryService chatMemoryService;

    private ChatMemoryHelper() {
        // 工具类，禁止实例化
    }

    /**
     * 初始化工具类（由 Spring 自动调用）
     *
     * @param service ChatMemoryService 实例
     */
    public static void init(ChatMemoryService service) {
        chatMemoryService = service;
        log.debug("ChatMemoryHelper initialized");
    }

    /**
     * 获取会话历史消息（不含思考内容，用于上下文）
     *
     * @param conversationId 会话ID
     * @return 消息列表
     */
    public static Mono<List<Message>> getHistory(String conversationId) {
        checkInitialized();
        return chatMemoryService.getHistory(conversationId);
    }

    /**
     * 获取会话历史消息（带限制）
     *
     * @param conversationId 会话ID
     * @param maxMessages    最大消息数
     * @param maxTokens      最大token数
     * @return 消息列表
     */
    public static Mono<List<Message>> getHistory(String conversationId, Integer maxMessages, Integer maxTokens) {
        checkInitialized();
        return chatMemoryService.getHistory(conversationId, maxMessages, maxTokens);
    }

    /**
     * 获取会话历史记录（含思考内容，用于前端展示）
     *
     * @param conversationId 会话ID
     * @return 消息记录列表
     */
    public static Mono<List<ChatMessageRecord>> getHistoryRecords(String conversationId) {
        checkInitialized();
        return chatMemoryService.getHistoryRecords(conversationId);
    }

    /**
     * 获取会话历史记录（带限制，含思考内容）
     *
     * @param conversationId 会话ID
     * @param maxMessages    最大消息数
     * @param maxTokens      最大token数
     * @return 消息记录列表
     */
    public static Mono<List<ChatMessageRecord>> getHistoryRecords(String conversationId, Integer maxMessages, Integer maxTokens) {
        checkInitialized();
        return chatMemoryService.getHistoryRecords(conversationId, maxMessages, maxTokens);
    }

    /**
     * 清空会话历史（逻辑删除）
     *
     * @param conversationId 会话ID
     * @return 完成信号
     */
    public static Mono<Void> clearHistory(String conversationId) {
        checkInitialized();
        return chatMemoryService.clearHistory(conversationId);
    }

    /**
     * 删除会话（逻辑删除）
     *
     * @param conversationId 会话ID
     * @return 完成信号
     */
    public static Mono<Void> deleteConversation(String conversationId) {
        checkInitialized();
        return chatMemoryService.deleteConversation(conversationId);
    }

    /**
     * 删除单条消息
     *
     * @param conversationId 会话ID
     * @param messageId      消息ID
     * @return 完成信号
     */
    public static Mono<Void> deleteMessage(String conversationId, Long messageId) {
        checkInitialized();
        return chatMemoryService.deleteMessage(conversationId, messageId);
    }

    /**
     * 获取所有会话ID列表
     *
     * @return 会话ID列表
     */
    public static Mono<List<String>> getConversationIds() {
        checkInitialized();
        return chatMemoryService.getConversationIds();
    }

    /**
     * 同步获取会话历史消息
     *
     * @param conversationId 会话ID
     * @return 消息列表
     */
    public static List<Message> getHistorySync(String conversationId) {
        return getHistory(conversationId).block();
    }

    /**
     * 同步获取会话历史记录（含思考内容）
     *
     * @param conversationId 会话ID
     * @return 消息记录列表
     */
    public static List<ChatMessageRecord> getHistoryRecordsSync(String conversationId) {
        return getHistoryRecords(conversationId).block();
    }

    /**
     * 同步清空会话历史
     *
     * @param conversationId 会话ID
     */
    public static void clearHistorySync(String conversationId) {
        clearHistory(conversationId).block();
    }

    /**
     * 同步删除单条消息
     *
     * @param conversationId 会话ID
     * @param messageId      消息ID
     */
    public static void deleteMessageSync(String conversationId, Long messageId) {
        deleteMessage(conversationId, messageId).block();
    }

    /**
     * 同步删除会话
     *
     * @param conversationId 会话ID
     */
    public static void deleteConversationSync(String conversationId) {
        deleteConversation(conversationId).block();
    }

    /**
     * 同步获取所有会话ID列表
     *
     * @return 会话ID列表
     */
    public static List<String> getConversationIdsSync() {
        return getConversationIds().block();
    }

    private static void checkInitialized() {
        if (chatMemoryService == null) {
            throw new IllegalStateException("ChatMemoryHelper not initialized. " +
                "Please ensure ChatMemoryService is injected via Spring.");
        }
    }
}