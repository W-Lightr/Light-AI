package cn.lightr.ai.core.middleware.builtin;

import cn.lightr.ai.core.logger.AIRequestLogger;
import cn.lightr.ai.core.message.ChatMessage;
import cn.lightr.ai.core.message.ReqMessage;
import cn.lightr.ai.core.message.StreamChunk;
import cn.lightr.ai.core.middleware.*;
import cn.lightr.ai.core.util.ChatMessageUtil;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 请求日志记录中间件
 * 将请求和响应数据传递给用户实现的 AIRequestLogger
 *
 * @author Lightr
 */
@Slf4j
public class RequestLoggerMiddleware implements Middleware<ChatMessage>, StreamMiddleware {

    private final AIRequestLogger logger;
    private final AIRequestLogger.Simple simpleLogger;

    /**
     * 构造函数：支持完整的 AIRequestLogger
     */
    public RequestLoggerMiddleware(AIRequestLogger logger) {
        this.logger = logger;
        this.simpleLogger = null;
    }

    /**
     * 构造函数：支持简化的 AIRequestLogger.Simple
     */
    public RequestLoggerMiddleware(AIRequestLogger.Simple simpleLogger) {
        this.logger = null;
        this.simpleLogger = simpleLogger;
    }

    /**
     * 普通对话的日志记录
     */
    @Override
    public Mono<ChatMessage> execute(MiddlewareContext context, MiddlewareChain<ChatMessage> next) {
        long requestTime = System.currentTimeMillis();
        String providerId = context.getProviderConfig().getId();
        String model = context.getModel() != null ? context.getModel() : context.getProviderConfig().getModel();

        return next.proceed(context)
            .doOnSuccess(response -> {
                try {
                    long responseTime = System.currentTimeMillis();
                    ChatRequestLogImpl logData = ChatRequestLogImpl.builder()
                        .providerId(providerId)
                        .model(model)
                        .requestMessages(new ArrayList<>(context.getMessages()))
                        .systemPrompt(context.getSystemPrompt())
                        .responseMessage(response)
                        .requestTime(requestTime)
                        .responseTime(responseTime)
                        .duration(responseTime - requestTime)
                        .success(true)
                        .extraBody(buildExtraBody(context)).extraArgs(context.getExtraArgs())
                        .build();

                    // 调用用户实现的日志记录器
                    if (logger != null) {
                        logger.logChatRequest(logData);
                    } else if (simpleLogger != null) {
                        simpleLogger.log(new UnifiedRequestLogAdapter(logData));
                    }
                } catch (Exception e) {
                    log.error("Failed to log chat request", e);
                }
            })
            .doOnError(error -> {
                try {
                    long responseTime = System.currentTimeMillis();
                    ChatRequestLogImpl logData = ChatRequestLogImpl.builder()
                        .providerId(providerId)
                        .model(model)
                        .requestMessages(new ArrayList<>(context.getMessages()))
                        .systemPrompt(context.getSystemPrompt())
                        .responseMessage(null)
                        .requestTime(requestTime)
                        .responseTime(responseTime)
                        .duration(responseTime - requestTime)
                        .success(false)
                        .errorMessage(error.getMessage())
                        .extraBody(buildExtraBody(context)).extraArgs(context.getExtraArgs())
                        .build();

                    // 调用用户实现的日志记录器
                    if (logger != null) {
                        logger.logChatRequest(logData);
                    } else if (simpleLogger != null) {
                        simpleLogger.log(new UnifiedRequestLogAdapter(logData));
                    }
                } catch (Exception e) {
                    log.error("Failed to log failed chat request", e);
                }
            });
    }

    /**
     * 流式对话的日志记录
     */
    @Override
    public Flux<StreamChunk> execute(MiddlewareContext context, StreamMiddlewareChain next) {
        long requestTime = System.currentTimeMillis();
        String providerId = context.getProviderConfig().getId();
        String model = context.getModel() != null ? context.getModel() : context.getProviderConfig().getModel();

        List<StreamChunk> chunks = new ArrayList<>();
        StringBuilder fullContent = new StringBuilder();
        StringBuilder fullReasoning = new StringBuilder();
        int[] reasoningChunkCount = {0};

        return next.execute(context)
            .doOnNext(chunk -> {
                chunks.add(chunk);
                if (chunk.hasContent()) {
                    if (chunk.isReasoningBlock() && chunk.getReasoning() != null) {
                        fullReasoning.append(chunk.getReasoning());
                        reasoningChunkCount[0]++;
                    } else if (chunk.getContent() != null) {
                        fullContent.append(chunk.getContent());
                    }
                }
            })
            .doOnComplete(() -> {
                try {
                    long completeTime = System.currentTimeMillis();
                    StreamRequestLogImpl logData = StreamRequestLogImpl.builder()
                        .providerId(providerId)
                        .model(model)
                        .requestMessages(new ArrayList<>(context.getMessages()))
                        .systemPrompt(context.getSystemPrompt())
                        .streamChunks(new ArrayList<>(chunks))
                        .fullContent(fullContent.toString())
                        .fullReasoning(fullReasoning.toString())
                        .requestTime(requestTime)
                        .completeTime(completeTime)
                        .duration(completeTime - requestTime)
                        .totalChunks(chunks.size())
                        .reasoningChunks(reasoningChunkCount[0])
                        .totalLength(fullContent.length() + fullReasoning.length())
                        .success(true)
                        .extraBody(buildExtraBody(context)).extraArgs(context.getExtraArgs())
                        .build();

                    // 调用用户实现的日志记录器
                    if (logger != null) {
                        logger.logStreamRequest(logData);
                    } else if (simpleLogger != null) {
                        simpleLogger.log(new UnifiedRequestLogAdapter(logData));
                    }
                } catch (Exception e) {
                    log.error("Failed to log stream request", e);
                }
            })
            .doOnError(error -> {
                try {
                    long completeTime = System.currentTimeMillis();
                    StreamRequestLogImpl logData = StreamRequestLogImpl.builder()
                        .providerId(providerId)
                        .model(model)
                        .requestMessages(new ArrayList<>(context.getMessages()))
                        .systemPrompt(context.getSystemPrompt())
                        .streamChunks(new ArrayList<>(chunks))
                        .fullContent(fullContent.toString())
                        .fullReasoning(fullReasoning.toString())
                        .requestTime(requestTime)
                        .completeTime(completeTime)
                        .duration(completeTime - requestTime)
                        .totalChunks(chunks.size())
                        .reasoningChunks(reasoningChunkCount[0])
                        .totalLength(fullContent.length() + fullReasoning.length())
                        .success(false)
                        .errorMessage(error.getMessage())
                        .extraBody(buildExtraBody(context)).extraArgs(context.getExtraArgs())
                        .build();

                    // 调用用户实现的日志记录器
                    if (logger != null) {
                        logger.logStreamRequest(logData);
                    } else if (simpleLogger != null) {
                        simpleLogger.log(new UnifiedRequestLogAdapter(logData));
                    }
                } catch (Exception e) {
                    log.error("Failed to log failed stream request", e);
                }
            });
    }

    @Override
    public int getPriority() {
        return MiddlewarePriority.REQUEST_LOGGER;
    }

    /**
     * 构建额外参数
     */
    private Map<String, Object> buildExtraBody(MiddlewareContext context) {
        Map<String, Object> params = new HashMap<>();
        if (context.getTemperature() != null) {
            params.put("temperature", context.getTemperature());
        }
        if (context.getMaxTokens() != null) {
            params.put("maxTokens", context.getMaxTokens());
        }
        if (context.getStream() != null) {
            params.put("stream", context.getStream());
        }
        if (context.getExtraBody() != null) {
            params.putAll(context.getExtraBody());
        }
        return params;
    }

    /**
     * 普通对话请求日志实现
     */
    @Data
    @Builder
    @AllArgsConstructor
    private static class ChatRequestLogImpl implements AIRequestLogger.ChatRequestLog {
        private String providerId;
        private String model;
        private List<ReqMessage> requestMessages;
        private String systemPrompt;
        private ChatMessage responseMessage;
        private long requestTime;
        private long responseTime;
        private long duration;
        private boolean success;
        private String errorMessage;
        private Map<String, Object> extraBody;
        private Map<String, Object> extraArgs;

        @Override
        public Map<String, Object> getExtraParams() {
            return extraBody;
        }
    }

    /**
     * 流式对话请求日志实现
     */
    @Data
    @Builder
    @AllArgsConstructor
    private static class StreamRequestLogImpl implements AIRequestLogger.StreamRequestLog {
        private String providerId;
        private String model;
        private List<ReqMessage> requestMessages;
        private String systemPrompt;
        private List<StreamChunk> streamChunks;
        private String fullContent;
        private String fullReasoning;
        private long requestTime;
        private long completeTime;
        private long duration;
        private int totalChunks;
        private int reasoningChunks;
        private long totalLength;
        private boolean success;
        private String errorMessage;
        private Map<String, Object> extraArgs;
        private Map<String, Object> extraBody;

        @Override
        public Map<String, Object> getExtraParams() {
            return extraBody;
        }
    }

    /**
     * 统一请求日志适配器
     * 将 ChatRequestLog 或 StreamRequestLog 适配为 UnifiedRequestLog
     */
    @Data
    private static class UnifiedRequestLogAdapter implements AIRequestLogger.UnifiedRequestLog {
        private final boolean isStream;
        private final String providerId;
        private final String model;
        private final List<ReqMessage> requestMessages;
        private final String systemPrompt;
        private final String responseContent;
        private final ChatMessage responseMessage;
        private final List<StreamChunk> streamChunks;
        private final String fullContent;
        private final String fullReasoning;
        private final long requestTime;
        private final long completeTime;
        private final long duration;
        private final int totalChunks;
        private final int reasoningChunks;
        private final long totalLength;
        private final boolean success;
        private final String errorMessage;
        private final Map<String, Object> extraParams;

        /**
         * 从 ChatRequestLog 构造
         */
        public UnifiedRequestLogAdapter(ChatRequestLogImpl chatLog) {
            this.isStream = false;
            this.providerId = chatLog.getProviderId();
            this.model = chatLog.getModel();
            this.requestMessages = chatLog.getRequestMessages();
            this.systemPrompt = chatLog.getSystemPrompt();
            this.responseMessage = chatLog.getResponseMessage();
            this.responseContent = ChatMessageUtil.extractContent(chatLog.getResponseMessage());
            this.streamChunks = null;
            this.fullContent = this.responseContent;
            this.fullReasoning = null;
            this.requestTime = chatLog.getRequestTime();
            this.completeTime = chatLog.getResponseTime();
            this.duration = chatLog.getDuration();
            this.totalChunks = 0;
            this.reasoningChunks = 0;
            this.totalLength = this.responseContent != null ? this.responseContent.length() : 0;
            this.success = chatLog.isSuccess();
            this.errorMessage = chatLog.getErrorMessage();
            this.extraParams = chatLog.getExtraParams();
        }

        /**
         * 从 StreamRequestLog 构造
         */
        public UnifiedRequestLogAdapter(StreamRequestLogImpl streamLog) {
            this.isStream = true;
            this.providerId = streamLog.getProviderId();
            this.model = streamLog.getModel();
            this.requestMessages = streamLog.getRequestMessages();
            this.systemPrompt = streamLog.getSystemPrompt();
            this.responseMessage = null;
            this.responseContent = streamLog.getFullContent();
            this.streamChunks = streamLog.getStreamChunks();
            this.fullContent = streamLog.getFullContent();
            this.fullReasoning = streamLog.getFullReasoning();
            this.requestTime = streamLog.getRequestTime();
            this.completeTime = streamLog.getCompleteTime();
            this.duration = streamLog.getDuration();
            this.totalChunks = streamLog.getTotalChunks();
            this.reasoningChunks = streamLog.getReasoningChunks();
            this.totalLength = streamLog.getTotalLength();
            this.success = streamLog.isSuccess();
            this.errorMessage = streamLog.getErrorMessage();
            this.extraParams = streamLog.getExtraParams();
        }

    }
}
