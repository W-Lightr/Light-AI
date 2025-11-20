package cn.lightr.ai.core.middleware.builtin;

import cn.lightr.ai.core.message.ChatMessage;
import cn.lightr.ai.core.middleware.Middleware;
import cn.lightr.ai.core.middleware.MiddlewareChain;
import cn.lightr.ai.core.middleware.MiddlewareContext;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.stream.Collectors;

/**
 * @author Lightr
 * @Description 增强的日志中间件 - 详细打印请求和响应信息
 */
@Slf4j
public class LoggingMiddleware<T> implements Middleware<T> {

    private static final DateTimeFormatter TIME_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS")
                    .withZone(ZoneId.systemDefault());

    private static final ObjectMapper objectMapper = new ObjectMapper();

    private final boolean logRequestDetails;
    private final boolean logResponseDetails;
    private final int maxContentLength;

    /**
     * 默认构造函数 - 打印详细日志
     */
    public LoggingMiddleware() {
        this(true, true, 500);
    }

    /**
     * 自定义构造函数
     *
     * @param logRequestDetails 是否打印详细请求信息
     * @param logResponseDetails 是否打印详细响应信息
     * @param maxContentLength 内容最大长度（超过则截断）
     */
    public LoggingMiddleware(boolean logRequestDetails, boolean logResponseDetails, int maxContentLength) {
        this.logRequestDetails = logRequestDetails;
        this.logResponseDetails = logResponseDetails;
        this.maxContentLength = maxContentLength;
    }

    @Override
    public Mono<T> execute(MiddlewareContext context, MiddlewareChain<T> next) {
        long startTime = System.currentTimeMillis();
        String requestId = generateRequestId();
        String startTimeStr = TIME_FORMATTER.format(Instant.now());

        // 打印请求开始日志
        logRequestStart(context, requestId, startTimeStr);

        // 打印详细请求信息
        if (logRequestDetails) {
            logRequestDetails(context, requestId);
        }

        return next.proceed(context)
                .doOnSuccess(result -> {
                    long duration = System.currentTimeMillis() - startTime;
                    String endTimeStr = TIME_FORMATTER.format(Instant.now());

                    // 打印成功响应日志
                    logResponseSuccess(context, result, requestId, duration, endTimeStr);

                    // 打印详细响应信息
                    if (logResponseDetails && result instanceof ChatMessage) {
                        logResponseDetails((ChatMessage) result, requestId);
                    }
                })
                .doOnError(error -> {
                    long duration = System.currentTimeMillis() - startTime;
                    String endTimeStr = TIME_FORMATTER.format(Instant.now());

                    // 打印错误日志
                    logResponseError(context, error, requestId, duration, endTimeStr);
                });
    }

    /**
     * 打印请求开始日志
     */
    private void logRequestStart(MiddlewareContext context, String requestId, String startTime) {
        log.info("╔══════════════════════════════════════════════════════════════");
        log.info("║ AI请求开始");
        log.info("║ RequestID: {}", requestId);
        log.info("║ 时间: {}", startTime);
        log.info("║ Provider: {}", context.getProviderConfig().getId());
        log.info("║ 模型: {}", context.getModel() != null ? context.getModel() : context.getProviderConfig().getModel());
        log.info("║ 流式响应: {}", context.getStream());
        log.info("╚══════════════════════════════════════════════════════════════");
    }

    /**
     * 打印详细请求信息
     */
    private void logRequestDetails(MiddlewareContext context, String requestId) {
        log.info("┌────────────────────────────────────────────────────────────");
        log.info("│ [{}] 请求详细信息", requestId);
        log.info("├────────────────────────────────────────────────────────────");

        // 打印 Provider 配置
        log.info("│ Provider配置:");
        log.info("│   - ID: {}", context.getProviderConfig().getId());
        log.info("│   - Type: {}", context.getProviderConfig().getType());
        log.info("│   - BaseURL: {}", context.getProviderConfig().getBaseUrl());
        log.info("│   - Model: {}", context.getProviderConfig().getModel());
        log.info("│   - EngineType: {}", context.getProviderConfig().getEngineType());

        // 打印系统提示词
        if (context.getSystemPrompt() != null && !context.getSystemPrompt().isEmpty()) {
            log.info("│ 系统提示词: {}", truncate(context.getSystemPrompt(), maxContentLength));
        }

        // 打印参数配置
        log.info("│ 参数配置:");
        if (context.getTemperature() != null) {
            log.info("│   - Temperature: {}", context.getTemperature());
        }
        if (context.getMaxTokens() != null) {
            log.info("│   - MaxTokens: {}", context.getMaxTokens());
        }

        // 打印消息列表
        if (context.getMessages() != null && !context.getMessages().isEmpty()) {
            log.info("│ 消息列表 (共{}条):", context.getMessages().size());
            for (int i = 0; i < context.getMessages().size(); i++) {
                ChatMessage msg = context.getMessages().get(i);
                log.info("│   [{}] {}:", i + 1, msg.getRole());
                log.info("│       {}", truncate(msg.getContent(), maxContentLength));
            }
        }

        // 打印工具定义
        if (context.getTools() != null && !context.getTools().isEmpty()) {
            log.info("│ 工具定义 (共{}个):", context.getTools().size());
            String toolNames = context.getTools().stream()
                    .map(tool -> tool.getFunction().getName())
                    .collect(Collectors.joining(", "));
            log.info("│   {}", toolNames);
        }

        log.info("└────────────────────────────────────────────────────────────");
    }

    /**
     * 打印成功响应日志
     */
    private void logResponseSuccess(MiddlewareContext context, T result, String requestId,
                                    long duration, String endTime) {
        log.info("╔══════════════════════════════════════════════════════════════");
        log.info("║ AI请求成功");
        log.info("║ RequestID: {}", requestId);
        log.info("║ 时间: {}", endTime);
        log.info("║ Provider: {}", context.getProviderConfig().getId());
        log.info("║ 耗时: {}ms", duration);
        log.info("╚══════════════════════════════════════════════════════════════");
    }

    /**
     * 打印详细响应信息
     */
    private void logResponseDetails(ChatMessage response, String requestId) {
        log.info("┌────────────────────────────────────────────────────────────");
        log.info("│ [{}] 响应详细信息", requestId);
        log.info("├────────────────────────────────────────────────────────────");

        // 打印响应基本信息
        log.info("│ 响应ID: {}", response.getId());
        log.info("│ 角色: {}", response.getRole());
        log.info("│ 创建时间: {}", TIME_FORMATTER.format(response.getCreatedAt()));

        // 打印响应内容
        if (response.getContent() != null) {
            log.info("│ 内容长度: {} 字符", response.getContent().length());
            log.info("│ 内容预览:");
            log.info("│   {}", truncate(response.getContent(), maxContentLength));
        }

        // 打印Token使用情况
        if (response.getUsage() != null) {
            log.info("│ Token使用:");
            log.info("│   - Prompt Tokens: {}", response.getUsage().getPromptTokens());
            log.info("│   - Completion Tokens: {}", response.getUsage().getCompletionTokens());
            log.info("│   - Total Tokens: {}", response.getUsage().getTotalTokens());
        }

        // 打印工具调用
        if (response.getToolCalls() != null && !response.getToolCalls().isEmpty()) {
            log.info("│ 工具调用 (共{}个):", response.getToolCalls().size());
            response.getToolCalls().forEach(toolCall -> {
                log.info("│   - 函数: {}", toolCall.getFunction().getName());
                log.info("│     参数: {}", truncate(toolCall.getFunction().getArguments(), 200));
            });
        }

        // 打印附件信息
        if (response.getAttachments() != null && !response.getAttachments().isEmpty()) {
            log.info("│ 附件 (共{}个):", response.getAttachments().size());
            response.getAttachments().forEach(attachment -> {
                log.info("│   - 类型: {}, URL: {}", attachment.getType(), attachment.getUrl());
            });
        }

        log.info("└────────────────────────────────────────────────────────────");
    }

    /**
     * 打印错误日志
     */
    private void logResponseError(MiddlewareContext context, Throwable error, String requestId,
                                  long duration, String endTime) {
        log.error("╔══════════════════════════════════════════════════════════════");
        log.error("║ AI请求失败");
        log.error("║ RequestID: {}", requestId);
        log.error("║ 时间: {}", endTime);
        log.error("║ Provider: {}", context.getProviderConfig().getId());
        log.error("║ 耗时: {}ms", duration);
        log.error("║ 错误类型: {}", error.getClass().getSimpleName());
        log.error("║ 错误信息: {}", error.getMessage());
        log.error("╚══════════════════════════════════════════════════════════════");

        // 打印详细堆栈信息（info级别）
        if (log.isDebugEnabled()) {
            log.info("完整错误堆栈:", error);
        }
    }

    /**
     * 生成请求ID
     */
    private String generateRequestId() {
        return String.format("REQ-%d-%04d",
                System.currentTimeMillis(),
                (int)(Math.random() * 10000));
    }

    /**
     * 截断文本
     */
    private String truncate(String text, int maxLength) {
        if (text == null) {
            return "null";
        }
        if (text.length() <= maxLength) {
            return text;
        }
        return text.substring(0, maxLength) + "... (截断，总长度: " + text.length() + ")";
    }
}
