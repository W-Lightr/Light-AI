# Light AI 重试配置指南

## 概述

Light AI 框架提供了增强的智能重试机制，通过 `RetryMiddleware` 中间件实现。**重要**：框架默认禁用 Spring AI 的重试机制，改用自己实现的 `RetryMiddleware`，以避免多层重试叠加导致的问题。

## 核心特性

### 1. 禁用 Spring AI 默认重试

框架默认配置：
- ✅ **自动禁用** Spring AI 的默认重试机制
- ✅ **启用** Light AI 的 `RetryMiddleware`
- ✅ **避免**多层重试叠加导致的分段返回问题

### 2. 智能重试策略

框架的重试机制特点：
- 只对临时性错误（`TransientAiException`）进行重试
- 支持指数退避策略
- 详细的重试日志记录
- 可配置的重试参数

## 什么是临时性错误？

临时性错误（Transient Errors）是指由于临时性问题导致的失败，这些问题通常会自行恢复。在 Light AI 中，通过 `TransientAiException` 标识：

- **503 Service Unavailable**: 服务暂时不可用（最常见）
- **429 Too Many Requests**: 请求过多，需要等待
- **网络超时**: 临时性网络问题

**永久性错误不会重试**：
- **401 Unauthorized**: API Key 无效
- **400 Bad Request**: 请求参数错误
- **404 Not Found**: 资源不存在

## 配置说明

### 1. 基础配置

在 `application.yml` 中配置：

```yaml
lightr:
  ai:
    retry:
      # 是否启用重试中间件（默认: true）
      enabled: true
      
      # 最大重试次数（默认: 3）
      max-attempts: 3
      
      # 初始退避时间-秒（默认: 2）
      initial-backoff-seconds: 2
      
      # 最大退避时间-秒（默认: 10）
      max-backoff-seconds: 10
      
      # 是否只重试临时性错误（默认: true）
      # true: 只重试 TransientAiException (如503)
      # false: 重试所有错误
      only-retry-transient: true
      
      # 是否禁用Spring AI的默认重试（默认: true）
      # 强烈建议保持为true，避免双重重试
      disable-spring-ai-retry: true
```

### 2. 推荐配置

**生产环境推荐配置：**
```yaml
lightr:
  ai:
    retry:
      enabled: true
      max-attempts: 3
      initial-backoff-seconds: 2
      max-backoff-seconds: 10
      only-retry-transient: true
      disable-spring-ai-retry: true  # 必须为true
```

**测试环境配置（更激进的重试）：**
```yaml
lightr:
  ai:
    retry:
      enabled: true
      max-attempts: 5
      initial-backoff-seconds: 1
      max-backoff-seconds: 15
      only-retry-transient: true
      disable-spring-ai-retry: true
```

**禁用重试（不推荐）：**
```yaml
lightr:
  ai:
    retry:
      enabled: false
      disable-spring-ai-retry: true  # 仍然禁用Spring AI的重试
```

## 重试日志示例

### 正常重试流程

```log
2025-01-13 10:30:15 WARN  - 正在重试 (第 1/3 次) - 原因: 503 Service Unavailable
2025-01-13 10:30:17 WARN  - 正在重试 (第 2/3 次) - 原因: 503 Service Unavailable  
2025-01-13 10:30:21 INFO  - 重试成功，获得响应
```

### 重试耗尽

```log
2025-01-13 10:30:15 WARN  - 正在重试 (第 1/3 次) - 原因: 503 Service Unavailable
2025-01-13 10:30:17 WARN  - 正在重试 (第 2/3 次) - 原因: 503 Service Unavailable
2025-01-13 10:30:21 WARN  - 正在重试 (第 3/3 次) - 原因: 503 Service Unavailable
2025-01-13 10:30:27 ERROR - 重试次数已用尽 (3 次), 最后错误: 503 Service Unavailable
```

### 非临时性错误（不重试）

```log
2025-01-13 10:30:15 DEBUG - 非临时性错误，不重试: IllegalArgumentException
2025-01-13 10:30:15 ERROR - 请求失败: Invalid API key
```

## 常见问题

### Q1: 为什么要禁用 Spring AI 的重试？

**答：** 避免双重重试机制导致的问题：
- Spring AI 的重试 + Light AI 的重试 = 过多的重试次数
- 可能导致响应分段返回
- 日志混乱，难以追踪实际重试次数

Light AI 的 `RetryMiddleware` 提供了更智能的重试策略，包括：
- 只重试临时性错误
- 详细的日志记录
- 可配置的退避策略

### Q2: 如何完全禁用重试？

**答：** 有两种方式：

方式1：禁用 RetryMiddleware（推荐）
```yaml
lightr:
  ai:
    retry:
      enabled: false
      disable-spring-ai-retry: true  # 仍然禁用Spring AI的重试
```

方式2：设置重试次数为0（不推荐）
```yaml
lightr:
  ai:
    retry:
      enabled: true
      max-attempts: 0  # 但这样可能导致异常
```

### Q3: 如何启用 Spring AI 的重试？

**答：** 不推荐启用，但如果确实需要：

```yaml
lightr:
  ai:
    retry:
      enabled: false  # 禁用Light AI的重试
      disable-spring-ai-retry: false  # 启用Spring AI的重试
```

**警告：** 这样做可能导致响应分段返回和日志混乱。

### Q4: 503 错误会重试多少次？

**答：** 默认重试3次，总共会尝试4次（1次原始请求 + 3次重试）。

可以通过配置调整：
```yaml
lightr:
  ai:
    retry:
      max-attempts: 5  # 总共尝试6次
```

### Q5: 重试的退避策略是什么？

**答：** 使用指数退避策略：
- 第1次重试：等待 2 秒（initialBackoffSeconds）
- 第2次重试：等待 4 秒
- 第3次重试：等待 8 秒
- 最大等待：10 秒（maxBackoffSeconds）

退避时间计算：`min(initialBackoff * 2^(retryCount-1), maxBackoff)`

## 最佳实践

### 1. 生产环境配置建议

```yaml
lightr:
  ai:
    retry:
      enabled: true
      max-attempts: 3
      initial-backoff-seconds: 2
      max-backoff-seconds: 10
      only-retry-transient: true
      disable-spring-ai-retry: true  # 必须
    
    logging:
      enabled: true
      log-request-details: false  # 生产环境不打印详细请求
      log-response-details: true   # 打印响应用于监控
      max-content-length: 200      # 截断长内容
```

### 2. 开发环境配置建议

```yaml
lightr:
  ai:
    retry:
      enabled: true
      max-attempts: 2
      initial-backoff-seconds: 1
      max-backoff-seconds: 5
      only-retry-transient: true
      disable-spring-ai-retry: true
    
    logging:
      enabled: true
      log-request-details: true   # 打印详细请求
      log-response-details: true  # 打印详细响应
      max-content-length: 1000    # 更长的内容
```

### 3. 异常处理

即使有重试机制，也应该优雅地处理最终失败：

```java
try {
    ChatMessage response = lightAIClient.chat("deepseek", request);
    return response.getContent();
} catch (TransientAiException e) {
    // 临时性错误，重试已耗尽
    log.error("AI服务暂时不可用: {}", e.getMessage());
    return "服务暂时不可用，请稍后重试";
} catch (Exception e) {
    // 永久性错误
    log.error("AI调用失败: {}", e.getMessage());
    return "请求处理失败，请检查配置";
}
```

### 4. 监控建议

建议监控以下指标：
- 重试次数统计
- 重试成功率
- 503错误频率
- 平均响应时间（含重试）

## 技术细节

### 1. RetryMiddleware 实现

RetryMiddleware 使用 Project Reactor 的 retryWhen 机制：

```java
private Retry createRetrySpec() {
    Retry retrySpec = Retry.backoff(maxAttempts, initialBackoff)
            .maxBackoff(maxBackoff)
            .doBeforeRetry(retrySignal -> 
                log.warn("正在重试 (第 {}/{} 次) - 原因: {}", 
                    retrySignal.totalRetries() + 1,
                    maxAttempts,
                    retrySignal.failure().getMessage()))
            .filter(throwable -> throwable instanceof TransientAiException);
    return retrySpec;
}
```

### 2. Spring AI 重试禁用

在 `ChatOptionsBuilder` 中：
```java
if (disableSpringAiRetry) {
    log.debug("禁用Spring AI的默认重试机制");
    // 通过不设置RetryTemplate来禁用重试
    return OpenAiChatOptions.builder()
            .model(options.getModel())
            .temperature(options.getTemperature())
            // ... 其他参数
            .build();
}
```

### 3. 中间件顺序

在 `MiddlewareManager` 中，中间件按以下顺序注册：
```
1. RetryMiddleware (最外层)
   └─> 2. LoggingMiddleware (内层)
       └─> 3. 实际的 AI 调用
```

这样确保：
- RetryMiddleware 可以重试整个调用链
- LoggingMiddleware 记录每次重试的详细信息

## 总结

Light AI 的重试机制设计原则：
- ✅ **智能重试**：只重试临时性错误
- ✅ **避免重复**：禁用 Spring AI 的默认重试
- ✅ **详细日志**：记录每次重试的原因和结果
- ✅ **可配置性**：支持灵活的配置选项
- ✅ **指数退避**：避免过度请求

通过合理配置重试机制，可以显著提升应用的稳定性和用户体验。
