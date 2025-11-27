# AI 请求日志记录器使用指南

## 概述

Light AI Starter 提供了灵活的请求日志记录机制，允许使用方通过实现简单的接口来记录所有 AI 请求和响应数据。

## 核心接口

Light AI Starter 提供了两种日志记录接口：

### 1. 简化版接口（推荐）：AIRequestLogger.Simple

**只需实现一个方法**，同时处理流式和非流式日志，最简单易用！

```java
public interface Simple {
    void log(UnifiedRequestLog log);
}
```

### 2. 完整版接口：AIRequestLogger

需要实现两个方法，分别处理流式和非流式日志，功能更细致：

```java
public interface AIRequestLogger {
    /**
     * 记录普通对话请求
     */
    void logChatRequest(ChatRequestLog log);

    /**
     * 记录流式对话请求
     */
    void logStreamRequest(StreamRequestLog log);
}
```

### ChatRequestLog（普通对话日志）

```java
public interface ChatRequestLog {
    String getProviderId();           // 提供商 ID
    String getModel();                // 使用的模型
    List<ChatMessage> getRequestMessages();  // 请求消息列表
    String getSystemPrompt();         // 系统提示词
    ChatMessage getResponseMessage(); // 响应消息
    long getRequestTime();            // 请求时间（毫秒时间戳）
    long getResponseTime();           // 响应时间（毫秒时间戳）
    long getDuration();               // 耗时（毫秒）
    boolean isSuccess();              // 是否成功
    String getErrorMessage();         // 错误信息（如果失败）
    Map<String, Object> getExtraParams();  // 额外参数
}
```

### StreamRequestLog（流式对话日志）

```java
public interface StreamRequestLog {
    String getProviderId();           // 提供商 ID
    String getModel();                // 使用的模型
    List<ChatMessage> getRequestMessages();  // 请求消息列表
    String getSystemPrompt();         // 系统提示词
    List<StreamChunk> getStreamChunks();  // 所有流式块
    String getFullContent();          // 完整内容
    String getFullReasoning();        // 完整推理过程（如果有）
    long getRequestTime();            // 请求时间（毫秒时间戳）
    long getCompleteTime();           // 完成时间（毫秒时间戳）
    long getDuration();               // 耗时（毫秒）
    int getTotalChunks();             // 总块数
    int getReasoningChunks();         // 推理块数
    long getTotalLength();            // 总字符数
    boolean isSuccess();              // 是否成功
    String getErrorMessage();         // 错误信息（如果失败）
    Map<String, Object> getExtraParams();  // 额外参数
}
```

## 使用方式

### 方式一：简化版（推荐）⭐

只需实现 `AIRequestLogger.Simple` 接口的一个方法，通过 `isStream()` 判断类型：

```java
package com.example.myapp.logger;

import cn.lightr.ai.core.logger.AIRequestLogger;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class SimpleAILogger implements AIRequestLogger.Simple {

    @Override
    public void log(AIRequestLogger.UnifiedRequestLog logData) {
        // 通过 isStream() 判断是流式还是普通请求
        String type = logData.isStream() ? "Stream" : "Chat";
        
        log.info("{} Request - Provider: {}, Model: {}, Duration: {}ms, Success: {}",
                type,
                logData.getProviderId(),
                logData.getModel(),
                logData.getDuration(),
                logData.isSuccess());

        // 统一获取响应内容
        if (logData.isSuccess()) {
            log.debug("Response Content: {}", logData.getResponseContent());
            
            // 流式请求特有的推理内容
            if (logData.isStream() && logData.getFullReasoning() != null) {
                log.debug("Reasoning: {}", logData.getFullReasoning());
            }
        } else {
            log.error("Request failed: {}", logData.getErrorMessage());
        }
    }
}
```

### 方式二：完整版

实现 `AIRequestLogger` 接口的两个方法，分别处理不同类型：

#### 1. 实现 AIRequestLogger 接口

创建您自己的日志记录器实现：

```java
package com.example.myapp.logger;

import cn.lightr.ai.core.logger.AIRequestLogger;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class MyAIRequestLogger implements AIRequestLogger {

    @Override
    public void logChatRequest(ChatRequestLog logData) {
        log.info("Chat Request - Provider: {}, Model: {}, Duration: {}ms, Success: {}",
                logData.getProviderId(),
                logData.getModel(),
                logData.getDuration(),
                logData.isSuccess());

        // 记录请求消息
        log.debug("Request Messages: {}", logData.getRequestMessages());
        
        // 记录响应消息
        if (logData.isSuccess() && logData.getResponseMessage() != null) {
            log.debug("Response: {}", logData.getResponseMessage().getContent());
        } else if (!logData.isSuccess()) {
            log.error("Request failed: {}", logData.getErrorMessage());
        }

        // 可以保存到数据库
        // saveToDatabase(logData);
    }

    @Override
    public void logStreamRequest(StreamRequestLog logData) {
        log.info("Stream Request - Provider: {}, Model: {}, Duration: {}ms, Chunks: {}, Success: {}",
                logData.getProviderId(),
                logData.getModel(),
                logData.getDuration(),
                logData.getTotalChunks(),
                logData.isSuccess());

        // 记录完整内容
        if (logData.isSuccess()) {
            log.debug("Full Content: {}", logData.getFullContent());
            if (logData.getFullReasoning() != null && !logData.getFullReasoning().isEmpty()) {
                log.debug("Reasoning: {}", logData.getFullReasoning());
            }
        } else {
            log.error("Stream request failed: {}", logData.getErrorMessage());
        }

        // 可以保存到数据库
        // saveStreamToDatabase(logData);
    }
}
```

#### 2. 启用请求日志记录

在 `application.yml` 中启用：

```yaml
lightr:
  ai:
    # 启用请求日志记录器
    request-logger:
      enabled: true
```

## 完整示例

### 示例 1：简化版 - 打印到控制台

```java
@Slf4j
@Component
public class ConsoleLogger implements AIRequestLogger.Simple {

    @Override
    public void log(UnifiedRequestLog log) {
        log.info("[{}] {} | {} | {}ms | {}",
                log.isStream() ? "STREAM" : "CHAT",
                log.getProviderId(),
                log.getModel(),
                log.getDuration(),
                log.isSuccess() ? "SUCCESS" : "FAILED");
                
        if (!log.isSuccess()) {
            log.error("Error: {}", log.getErrorMessage());
        }
    }
}
```

### 示例 2：简化版 - 保存到数据库

```java
@Component
@RequiredArgsConstructor
public class DatabaseLogger implements AIRequestLogger.Simple {

    private final AIRequestLogRepository repository;
    private final ObjectMapper objectMapper;

    @Override
    public void log(UnifiedRequestLog logData) {
        try {
            AIRequestLogEntity entity = new AIRequestLogEntity();
            entity.setProviderId(logData.getProviderId());
            entity.setModel(logData.getModel());
            entity.setRequestMessages(objectMapper.writeValueAsString(logData.getRequestMessages()));
            entity.setSystemPrompt(logData.getSystemPrompt());
            entity.setResponseContent(logData.getResponseContent());
            entity.setRequestTime(logData.getRequestTime());
            entity.setCompleteTime(logData.getCompleteTime());
            entity.setDuration(logData.getDuration());
            entity.setSuccess(logData.isSuccess());
            entity.setErrorMessage(logData.getErrorMessage());
            entity.setIsStream(logData.isStream());
            entity.setTotalChunks(logData.getTotalChunks());
            entity.setExtraParams(objectMapper.writeValueAsString(logData.getExtraParams()));
            entity.setCreatedAt(LocalDateTime.now());

            repository.save(entity);
        } catch (Exception e) {
            log.error("Failed to save request log", e);
        }
    }
}
```

### 示例 3：完整版 - 分别处理流式和非流式

#### 3.1 创建数据库实体

```java
@Entity
@Table(name = "ai_request_log")
@Data
public class AIRequestLogEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String providerId;
    private String model;
    
    @Column(columnDefinition = "TEXT")
    private String requestMessages;
    
    @Column(columnDefinition = "TEXT")
    private String systemPrompt;
    
    @Column(columnDefinition = "TEXT")
    private String responseContent;
    
    private Long requestTime;
    private Long responseTime;
    private Long duration;
    
    private Boolean success;
    private String errorMessage;
    
    private Boolean isStream;
    private Integer totalChunks;
    
    @Column(columnDefinition = "TEXT")
    private String extraParams;

    private LocalDateTime createdAt;
}
```

#### 3.2 创建 Repository

```java
public interface AIRequestLogRepository extends JpaRepository<AIRequestLogEntity, Long> {
    List<AIRequestLogEntity> findByProviderId(String providerId);
    List<AIRequestLogEntity> findBySuccess(Boolean success);
}
```

#### 3.3 实现完整的日志记录器

```java
@Slf4j
@Component
@RequiredArgsConstructor
public class DatabaseAIRequestLogger implements AIRequestLogger {

    private final AIRequestLogRepository repository;
    private final ObjectMapper objectMapper;

    @Override
    public void logChatRequest(ChatRequestLog logData) {
        try {
            AIRequestLogEntity entity = new AIRequestLogEntity();
            entity.setProviderId(logData.getProviderId());
            entity.setModel(logData.getModel());
            entity.setRequestMessages(objectMapper.writeValueAsString(logData.getRequestMessages()));
            entity.setSystemPrompt(logData.getSystemPrompt());
            
            if (logData.getResponseMessage() != null) {
                entity.setResponseContent(logData.getResponseMessage().getContent());
            }
            
            entity.setRequestTime(logData.getRequestTime());
            entity.setResponseTime(logData.getResponseTime());
            entity.setDuration(logData.getDuration());
            entity.setSuccess(logData.isSuccess());
            entity.setErrorMessage(logData.getErrorMessage());
            entity.setIsStream(false);
            entity.setExtraParams(objectMapper.writeValueAsString(logData.getExtraParams()));
            entity.setCreatedAt(LocalDateTime.now());

            repository.save(entity);
            log.debug("Saved chat request log to database: id={}", entity.getId());
        } catch (Exception e) {
            log.error("Failed to save chat request log to database", e);
        }
    }

    @Override
    public void logStreamRequest(StreamRequestLog logData) {
        try {
            AIRequestLogEntity entity = new AIRequestLogEntity();
            entity.setProviderId(logData.getProviderId());
            entity.setModel(logData.getModel());
            entity.setRequestMessages(objectMapper.writeValueAsString(logData.getRequestMessages()));
            entity.setSystemPrompt(logData.getSystemPrompt());
            entity.setResponseContent(logData.getFullContent());
            entity.setRequestTime(logData.getRequestTime());
            entity.setResponseTime(logData.getCompleteTime());
            entity.setDuration(logData.getDuration());
            entity.setSuccess(logData.isSuccess());
            entity.setErrorMessage(logData.getErrorMessage());
            entity.setIsStream(true);
            entity.setTotalChunks(logData.getTotalChunks());
            entity.setExtraParams(objectMapper.writeValueAsString(logData.getExtraParams()));
            entity.setCreatedAt(LocalDateTime.now());

            repository.save(entity);
            log.debug("Saved stream request log to database: id={}", entity.getId());
        } catch (Exception e) {
            log.error("Failed to save stream request log to database", e);
        }
    }
}
```

## 工作流程

```
用户调用 LightAIClient
    ↓
进入 MiddlewareChain
    ↓
RetryMiddleware（如果启用）
    ↓
RequestLoggerMiddleware
    ├─ 记录请求开始时间
    ├─ 收集请求数据（messages, model, etc.）
    ├─ 调用 next.proceed()
    ├─ 收集响应数据（response, duration）
    └─ 调用 aiRequestLogger.logChatRequest() 或 logStreamRequest()
        ↓
    用户实现的 AIRequestLogger
        ├─ 打印日志
        ├─ 保存到数据库
        ├─ 发送到监控系统
        └─ 其他自定义处理
```

## 中间件顺序

Light AI Starter 按以下顺序执行中间件：

1. **RetryMiddleware** - 重试机制（最外层）
2. **RequestLoggerMiddleware** - 请求日志记录（用户实现）
3. **UnifiedLoggingMiddleware** - 统一日志（框架内置）

这样的顺序确保：
- 重试时每次尝试都会被记录
- 用户的日志记录器可以获取完整的请求响应数据
- 框架的基础日志在最内层

## 配置选项

```yaml
lightr:
  ai:
    # 启用请求日志记录器（必须）
    request-logger:
      enabled: true
    
    # 可选：同时启用框架的统一日志
    logging:
      enabled: true
      log-request-details: true
      log-response-details: true
      max-content-length: 500
```

## 最佳实践

### 1. 异步处理

对于数据库写入等耗时操作，建议使用异步处理：

```java
@Slf4j
@Component
@RequiredArgsConstructor
public class AsyncAIRequestLogger implements AIRequestLogger {

    private final AIRequestLogRepository repository;
    private final ObjectMapper objectMapper;
    
    @Async
    @Override
    public void logChatRequest(ChatRequestLog logData) {
        // 异步保存到数据库
        saveToDatabase(logData);
    }

    @Async
    @Override
    public void logStreamRequest(StreamRequestLog logData) {
        // 异步保存到数据库
        saveStreamToDatabase(logData);
    }
}
```

记得启用异步支持：

```java
@Configuration
@EnableAsync
public class AsyncConfig {
    @Bean
    public Executor taskExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(5);
        executor.setQueueCapacity(100);
        executor.setThreadNamePrefix("ai-logger-");
        executor.initialize();
        return executor;
    }
}
```

### 2. 错误处理

确保日志记录失败不影响主业务：

```java
@Override
public void logChatRequest(ChatRequestLog logData) {
    try {
        // 记录日志逻辑
        saveToDatabase(logData);
    } catch (Exception e) {
        // 只记录错误，不抛出异常
        log.error("Failed to log chat request", e);
    }
}
```

### 3. 数据脱敏

对敏感信息进行脱敏：

```java
@Override
public void logChatRequest(ChatRequestLog logData) {
    // 脱敏处理
    String maskedContent = maskSensitiveData(logData.getResponseMessage().getContent());
    
    AIRequestLogEntity entity = new AIRequestLogEntity();
    entity.setResponseContent(maskedContent);
    // ...
    repository.save(entity);
}

private String maskSensitiveData(String content) {
    // 实现脱敏逻辑
    return content.replaceAll("\\d{11}", "***********");  // 手机号脱敏
}
```

### 4. 日志采样

对于高并发场景，可以使用采样策略：

```java
@Component
public class SamplingAIRequestLogger implements AIRequestLogger {

    private final Random random = new Random();
    private final double samplingRate = 0.1; // 10% 采样率

    @Override
    public void logChatRequest(ChatRequestLog logData) {
        if (random.nextDouble() < samplingRate) {
            // 只记录 10% 的请求
            saveToDatabase(logData);
        }
    }
}
```

## 常见问题

### Q1: 如何只记录失败的请求？

```java
@Override
public void logChatRequest(ChatRequestLog logData) {
    if (!logData.isSuccess()) {
        // 只记录失败的请求
        saveToDatabase(logData);
    }
}
```

### Q2: 如何按提供商分别处理？

```java
@Override
public void logChatRequest(ChatRequestLog logData) {
    switch (logData.getProviderId()) {
        case "openai":
            saveToOpenAILog(logData);
            break;
        case "zhipuai":
            saveToZhiPuLog(logData);
            break;
        default:
            saveToDefaultLog(logData);
    }
}
```

### Q3: 如何导出日志数据？

```java
@Service
@RequiredArgsConstructor
public class AILogExportService {
    
    private final AIRequestLogRepository repository;
    
    public List<AIRequestLogEntity> exportLogs(LocalDateTime start, LocalDateTime end) {
        return repository.findByCreatedAtBetween(start, end);
    }
    
    public void exportToCsv(String filePath) throws IOException {
        List<AIRequestLogEntity> logs = repository.findAll();
        // 实现 CSV 导出逻辑
    }
}
```

## 总结

通过实现 `AIRequestLogger` 接口，您可以：
- ✅ 记录所有 AI 请求和响应
- ✅ 保存到数据库进行分析
- ✅ 监控 AI 调用性能
- ✅ 追踪错误和异常
- ✅ 实现自定义的业务逻辑

这个机制完全由中间件自动处理，您只需要实现接口并注册为 Spring Bean 即可。
