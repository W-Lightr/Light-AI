package cn.lightr.ai.core.middleware.builtin;

import cn.lightr.ai.core.message.ChatMessage;
import cn.lightr.ai.core.middleware.Middleware;
import cn.lightr.ai.core.middleware.MiddlewareChain;
import cn.lightr.ai.core.middleware.MiddlewareContext;
import cn.lightr.ai.core.util.ChatMessageUtil;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Mono;

/**
 * @author Lightr
 * @Description 简洁的日志中间件 - 单行日志输出
 */
@Slf4j
public class LoggingMiddleware<T> implements Middleware<T> {

    private final boolean logRequestDetails;
    private final boolean logResponseDetails;
    private final int maxContentLength;

    public LoggingMiddleware() {
        this(true, true, 100);
    }

    public LoggingMiddleware(boolean logRequestDetails, boolean logResponseDetails, int maxContentLength) {
        this.logRequestDetails = logRequestDetails;
        this.logResponseDetails = logResponseDetails;
        this.maxContentLength = maxContentLength;
    }

    @Override
    public Mono<T> execute(MiddlewareContext context, MiddlewareChain<T> next) {
        long startTime = System.currentTimeMillis();

        // 打印请求日志
        if (logRequestDetails) {
            String model = context.getModel() != null ? context.getModel() : context.getProviderConfig().getModel();
            String firstMsg = context.getMessages() != null && !context.getMessages().isEmpty()
                    ? truncate(context.getMessages().get(0).getContent(), maxContentLength)
                    : "";
            log.debug("[AI请求] Provider={}, Model={}, Message={}",
                    context.getProviderConfig().getId(), model, firstMsg);
        }

        return next.proceed(context)
                .doOnSuccess(result -> {
                    long duration = System.currentTimeMillis() - startTime;
                    if (logResponseDetails && result instanceof ChatMessage) {
                        ChatMessage msg = (ChatMessage) result;
                        String content = truncate(ChatMessageUtil.extractContent(msg), maxContentLength);
                        log.debug("[AI响应] Provider={}, 耗时={}ms, 内容={}",
                                context.getProviderConfig().getId(), duration, content);
                    } else {
                        log.debug("[AI响应] Provider={}, 耗时={}ms",
                                context.getProviderConfig().getId(), duration);
                    }
                })
                .doOnError(error -> {
                    long duration = System.currentTimeMillis() - startTime;
                    log.error("[AI失败] Provider={}, 耗时={}ms, 错误={}",
                            context.getProviderConfig().getId(), duration, error.getMessage());
                });
    }

    private String truncate(String text, int maxLength) {
        if (text == null) return "";
        if (text.length() <= maxLength) return text;
        return text.substring(0, maxLength) + "...";
    }
}
