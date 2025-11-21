# Light AI 日志中间件使用指南

## 概述

增强的 `LoggingMiddleware` 可以详细打印 Spring AI 的请求和响应信息，帮助开发者调试和监控 AI 调用。

## 功能特性

- ✅ **美观的日志格式**：使用边框和图标，日志清晰易读
- ✅ **详细的请求信息**：Provider配置、消息列表、参数设置
- ✅ **详细的响应信息**：响应内容、Token使用、工具调用
- ✅ **性能监控**：自动记录每次请求的耗时
- ✅ **错误追踪**：完整的错误信息和堆栈
- ✅ **可配置**：支持自定义日志详细程度

## 快速开始

### 默认启用

LoggingMiddleware 默认已启用，无需额外配置。

启动项目后，每次 AI 调用都会自动打印日志。

### 配置选项

在 `application.yml` 中配置：

```yaml
lightr:
  ai:
    logging:
      enabled: true                  # 是否启用日志中间件
      log-request-details: true      # 是否打印详细请求信息
      log-response-details: true     # 是否打印详细响应信息
      max-content-length: 500        # 内容最大长度（字符）
```

### 日志级别配置

LoggingMiddleware 使用不同的日志级别：

- **INFO 级别**：基本信息（请求开始、完成、耗时）
- **DEBUG 级别**：详细信息（完整请求、响应内容）
- **ERROR 级别**：错误信息

在 `application.yml` 中配置日志级别：

```yaml
logging:
  level:
    cn.lightr.ai.core.middleware.builtin.LoggingMiddleware: DEBUG
```

## 日志示例

### 基本日志（INFO级别）

```
╔══════════════════════════════════════════════════════════════
║ AI请求开始
║ RequestID: REQ-1700123456789-1234
║ 时间: 2024-11-18 10:30:15.123
║ Provider: openai
║ 模型: gpt-4
║ 流式响应: false
╚══════════════════════════════════════════════════════════════

╔══════════════════════════════════════════════════════════════
║ AI请求成功
║ RequestID: REQ-1700123456789-1234
║ 时间: 2024-11-18 10:30:18.456
║ Provider: openai
║ 耗时: 3333ms
╚══════════════════════════════════════════════════════════════
```

### 详细请求日志（DEBUG级别）

```
┌────────────────────────────────────────────────────────────
│ [REQ-1700123456789-1234] 请求详细信息
├────────────────────────────────────────────────────────────
│ Provider配置:
│   - ID: openai
│   - Type: openai
│   - BaseURL: https://api.openai.com/v1
│   - Model: gpt-4
│   - EngineType: spring-ai
│ 系统提示词: 你是一个有帮助的AI助手
│ 参数配置:
│   - Temperature: 0.7
│   - MaxTokens: 1000
│ 消息列表 (共2条):
│   [1] SYSTEM:
│       你是一个有帮助的AI助手
│   [2] USER:
│       解释一下什么是微服务架构
│ 工具定义 (共0个):
└────────────────────────────────────────────────────────────
```

### 详细响应日志（DEBUG级别）

```
┌────────────────────────────────────────────────────────────
│ [REQ-1700123456789-1234] 响应详细信息
├────────────────────────────────────────────────────────────
│ 响应ID: chatcmpl-abc123
│ 角色: ASSISTANT
│ 创建时间: 2024-11-18 10:30:18.456
│ 内容长度: 856 字符
│ 内容预览:
│   微服务架构是一种将单一应用程序开发为一组小型服务的方法...
│ Token使用:
│   - Prompt Tokens: 45
│   - Completion Tokens: 178
│   - Total Tokens: 223
└────────────────────────────────────────────────────────────
```

### 错误日志

```
╔══════════════════════════════════════════════════════════════
║ AI请求失败
║ RequestID: REQ-1700123456789-1234
║ 时间: 2024-11-18 10:30:16.789
║ Provider: openai
║ 耗时: 1456ms
║ 错误类型: TransientAiException
║ 错误信息: 503 - The model is overloaded. Please try again later.
╚══════════════════════════════════════════════════════════════
```

## 使用场景

### 场景1：开发调试

在开发环境启用完整的详细日志：

```yaml
# application-dev.yml
logging:
  level:
    cn.lightr.ai.core.middleware.builtin.LoggingMiddleware: DEBUG

lightr:
  ai:
    logging:
      enabled: true
      log-request-details: true
      log-response-details: true
      max-content-length: 1000
```

### 场景2：生产监控

在生产环境只启用基本日志：

```yaml
# application-prod.yml
logging:
  level:
    cn.lightr.ai.core.middleware.builtin.LoggingMiddleware: INFO

lightr:
  ai:
    logging:
      enabled: true
      log-request-details: false
      log-response-details: false
      max-content-length: 200
```

### 场景3：性能分析

关注请求耗时和Token使用：

```yaml
lightr:
  ai:
    logging:
      enabled: true
      log-request-details: false
      log-response-details: true    # 保留响应日志以查看Token使用
      max-content-length: 0
```

### 场景4：禁用日志

完全禁用日志中间件：

```yaml
lightr:
  ai:
    logging:
      enabled: false
```

## 自定义日志处理

### 方式一：自定义 LoggingMiddleware

```java
@Configuration
public class CustomLoggingConfig {
    
    @Bean
    public LoggingMiddleware<ChatMessage> loggingMiddleware() {
        // 自定义配置：只打印请求，不打印响应
        return new LoggingMiddleware<>(
            true,   // logRequestDetails
            false,  // logResponseDetails
            300     // maxContentLength
        );
    }
}
```

### 方式二：实现自己的中间件

```java
@Slf4j
public class CustomLoggingMiddleware implements Middleware<ChatMessage> {
    
    @Override
    public Mono<ChatMessage> execute(MiddlewareContext context, 
                                     MiddlewareChain<ChatMessage> next) {
        // 自定义日志逻辑
        log.info("自定义日志: Provider={}", context.getProviderConfig().getId());
        
        return next.proceed(context)
                .doOnSuccess(response -> {
                    log.info("响应长度: {}", response.getContent().length());
                });
    }
}
```

然后注册：

```java
@Configuration
public class MiddlewareConfig {
    
    @Bean
    public MiddlewareManager<ChatMessage> middlewareManager(
            CustomLoggingMiddleware customLogging) {
        MiddlewareManager<ChatMessage> manager = new MiddlewareManager<>();
        manager.addMiddleware(customLogging);
        return manager;
    }
}
```

## 日志集成

### 集成 ELK（Elasticsearch + Logstash + Kibana）

在 `logback-spring.xml` 中配置：

```xml
<configuration>
    <appender name="LOGSTASH" class="net.logstash.logback.appender.LogstashTcpSocketAppender">
        <destination>logstash-host:5000</destination>
        <encoder class="net.logstash.logback.encoder.LogstashEncoder">
            <customFields>{"app":"light-ai"}</customFields>
        </encoder>
    </appender>
    
    <logger name="cn.lightr.ai.core.middleware.builtin.LoggingMiddleware" 
            level="INFO" additivity="false">
        <appender-ref ref="LOGSTASH"/>
    </logger>
</configuration>
```

### 集成 SLF4J + MDC

添加请求追踪：

```java
@Slf4j
public class TracingLoggingMiddleware implements Middleware<ChatMessage> {
    
    @Override
    public Mono<ChatMessage> execute(MiddlewareContext context, 
                                     MiddlewareChain<ChatMessage> next) {
        String requestId = UUID.randomUUID().toString();
        
        return Mono.deferContextual(contextView -> {
            MDC.put("requestId", requestId);
            MDC.put("provider", context.getProviderConfig().getId());
            
            try {
                log.info("AI请求开始");
                return next.proceed(context)
                        .doFinally(signal -> MDC.clear());
            } finally {
                // 确保清理
            }
        });
    }
}
```

## 性能影响

LoggingMiddleware 对性能的影响很小：

- **INFO 级别**：几乎无影响（<1ms）
- **DEBUG 级别**：轻微影响（1-5ms），主要来自字符串操作

如果对性能要求极高，可以：
1. 在生产环境使用 INFO 级别
2. 禁用详细日志（`log-request-details: false`）
3. 减小 `max-content-length`
4. 完全禁用日志中间件

## 常见问题

### Q1: 如何只打印错误日志？

```yaml
logging:
  level:
    cn.lightr.ai.core.middleware.builtin.LoggingMiddleware: ERROR
```

### Q2: 如何在特定环境禁用日志？

```yaml
# application-test.yml
lightr:
  ai:
    logging:
      enabled: false
```

### Q3: 日志内容被截断了怎么办？

增加 `max-content-length`：

```yaml
lightr:
  ai:
    logging:
      max-content-length: 2000  # 增加到2000字符
```

### Q4: 如何查看完整的错误堆栈？

设置 DEBUG 级别：

```yaml
logging:
  level:
    cn.lightr.ai.core.middleware.builtin.LoggingMiddleware: DEBUG
```

### Q5: 可以输出到文件吗？

在 `logback-spring.xml` 中配置文件输出：

```xml
<appender name="FILE" class="ch.qos.logback.core.rolling.RollingFileAppender">
    <file>logs/light-ai.log</file>
    <encoder>
        <pattern>%d{yyyy-MM-dd HH:mm:ss.SSS} [%thread] %-5level %logger{36} - %msg%n</pattern>
    </encoder>
</appender>

<logger name="cn.lightr.ai.core.middleware.builtin.LoggingMiddleware" level="INFO">
    <appender-ref ref="FILE"/>
</logger>
```

## 最佳实践

1. ✅ **开发环境**：启用 DEBUG 级别，打印详细信息
2. ✅ **测试环境**：启用 INFO 级别，关注性能和错误
3. ✅ **生产环境**：启用 INFO 级别，禁用详细日志
4. ✅ **性能分析**：关注 Token 使用和请求耗时
5. ✅ **问题排查**：临时启用 DEBUG 级别，完整日志
6. ✅ **日志归档**：使用 ELK 或其他日志系统集中管理

## 总结

LoggingMiddleware 提供了强大的日志功能，帮助开发者：

- 📊 监控 AI 调用性能
- 🐛 快速定位和解决问题
- 💰 跟踪 Token 使用和成本
- 📈 分析系统运行状况

通过合理配置，可以在不同环境中获得最佳的日志体验。
