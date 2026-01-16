package cn.lightr.ai.core.logger;

import cn.lightr.ai.core.message.ChatMessage;
import cn.lightr.ai.core.message.ReqMessage;
import cn.lightr.ai.core.message.StreamChunk;

import java.util.List;

/**
 * AI请求日志记录器接口
 * 使用方只需实现此接口，即可在Middleware中接收请求和响应数据
 *
 * @author Lightr
 */
public interface AIRequestLogger {

    /**
     * 记录普通对话请求
     *
     * @param log 请求日志对象
     */
    void logChatRequest(ChatRequestLog log);

    /**
     * 记录流式对话请求
     *
     * @param log 流式请求日志对象
     */
    void logStreamRequest(StreamRequestLog log);

    /**
     * 简化版：统一的AI请求日志记录器接口
     * 只需要实现一个方法，同时处理流式和非流式日志
     *
     * <p>使用示例：
     * <pre>{@code
     * @Component
     * public class MySimpleLogger implements AIRequestLogger.Simple {
     *     @Override
     *     public void log(UnifiedRequestLog log) {
     *         if (log.isStream()) {
     *             // 处理流式请求
     *             System.out.println("Stream: " + log.getFullContent());
     *         } else {
     *             // 处理普通请求
     *             System.out.println("Chat: " + log.getResponseContent());
     *         }
     *     }
     * }
     * }</pre>
     */
    interface Simple {
        /**
         * 记录AI请求（统一处理流式和非流式）
         *
         * @param log 统一的请求日志对象
         */
        void log(UnifiedRequestLog log);
    }

    /**
     * 统一的请求日志数据
     * 同时包含普通对话和流式对话的所有字段
     */
    interface UnifiedRequestLog {
        /**
         * 是否为流式请求
         */
        boolean isStream();

        /**
         * 获取Provider ID
         */
        String getProviderId();

        /**
         * 获取模型名称
         */
        String getModel();

        /**
         * 获取请求消息列表
         */
        List<ReqMessage> getRequestMessages();

        /**
         * 获取系统提示词
         */
        String getSystemPrompt();

        /**
         * 获取响应内容（普通请求的响应消息内容，流式请求为完整拼接内容）
         */
        String getResponseContent();

        /**
         * 获取响应消息对象（仅普通请求有效，流式请求返回null）
         */
        ChatMessage getResponseMessage();

        /**
         * 获取所有流式块（仅流式请求有效，普通请求返回null）
         */
        List<StreamChunk> getStreamChunks();

        /**
         * 获取完整内容（流式请求为拼接后的内容，普通请求同getResponseContent）
         */
        String getFullContent();

        /**
         * 获取完整推理内容（仅流式请求有效，普通请求返回null）
         */
        String getFullReasoning();

        /**
         * 获取请求时间戳（毫秒）
         */
        long getRequestTime();

        /**
         * 获取完成/响应时间戳（毫秒）
         */
        long getCompleteTime();

        /**
         * 获取耗时（毫秒）
         */
        long getDuration();

        /**
         * 获取总块数（仅流式请求有效，普通请求返回0）
         */
        int getTotalChunks();

        /**
         * 获取推理块数（仅流式请求有效，普通请求返回0）
         */
        int getReasoningChunks();

        /**
         * 获取总内容长度
         */
        long getTotalLength();

        /**
         * 是否成功
         */
        boolean isSuccess();

        /**
         * 获取错误信息（如果失败）
         */
        String getErrorMessage();

        /**
         * 获取额外参数
         */
        java.util.Map<String, Object> getExtraParams();
    }

    /**
     * 普通对话请求日志
     */
    interface ChatRequestLog {
        /**
         * 获取Provider ID
         */
        String getProviderId();

        /**
         * 获取模型名称
         */
        String getModel();

        /**
         * 获取请求消息列表
         */
        List<ReqMessage> getRequestMessages();

        /**
         * 获取系统提示词
         */
        String getSystemPrompt();

        /**
         * 获取响应消息（可能为null，表示请求失败）
         */
        ChatMessage getResponseMessage();

        /**
         * 获取请求时间戳（毫秒）
         */
        long getRequestTime();

        /**
         * 获取响应时间戳（毫秒）
         */
        long getResponseTime();

        /**
         * 获取耗时（毫秒）
         */
        long getDuration();

        /**
         * 是否成功
         */
        boolean isSuccess();

        /**
         * 获取错误信息（如果失败）
         */
        String getErrorMessage();

        /**
         * 获取额外参数
         */
        java.util.Map<String, Object> getExtraParams();
    }

    /**
     * 流式对话请求日志
     */
    interface StreamRequestLog {
        /**
         * 获取Provider ID
         */
        String getProviderId();

        /**
         * 获取模型名称
         */
        String getModel();

        /**
         * 获取请求消息列表
         */
        List<ReqMessage> getRequestMessages();

        /**
         * 获取系统提示词
         */
        String getSystemPrompt();

        /**
         * 获取所有流式块
         */
        List<StreamChunk> getStreamChunks();

        /**
         * 获取完整内容（拼接所有块）
         */
        String getFullContent();

        /**
         * 获取完整推理内容（如果有）
         */
        String getFullReasoning();

        /**
         * 获取请求时间戳（毫秒）
         */
        long getRequestTime();

        /**
         * 获取完成时间戳（毫秒）
         */
        long getCompleteTime();

        /**
         * 获取耗时（毫秒）
         */
        long getDuration();

        /**
         * 获取总块数
         */
        int getTotalChunks();

        /**
         * 获取推理块数
         */
        int getReasoningChunks();

        /**
         * 获取总内容长度
         */
        long getTotalLength();

        /**
         * 是否成功
         */
        boolean isSuccess();

        /**
         * 获取错误信息（如果失败）
         */
        String getErrorMessage();

        /**
         * 获取额外参数
         */
        java.util.Map<String, Object> getExtraParams();
    }
}
