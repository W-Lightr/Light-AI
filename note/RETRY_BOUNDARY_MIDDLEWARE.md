# 重试边界中间件设计文档

## 概述

`RetryBoundaryMiddleware` 是一个特殊的**空中间件**，用于在 `RetryMiddleware` 和 `RequestLoggerMiddleware` 之间建立边界，解决 Reactor 响应式流中的错误信号传播问题。

## 问题背景

### 原始问题

在使用 `RetryMiddleware` 时遇到了一个 Reactor 特有的问题：

```java
// RetryMiddleware 使用 retryWhen()
return next.proceed(context)
    .retryWhen(retrySpec);  // 👈 这里会捕获错误并重新订阅
```

**问题**：`retryWhen()` 会捕获错误信号并重新订阅上游，导致：
1. ❌ 内层的 `RequestLoggerMiddleware` 收不到最终的错误信号
2. ❌ 只能接收到每次重试的错误，无法记录最终失败
3. ❌ 使用 `.doFinally()` 虽然能解决，但无法区分成功和失败

### 中间件层级关系

**问题场景**（RequestLogger 在 Retry 内部）：
```
[10] RetryMiddleware - retryWhen() 捕获所有错误
  ↓
[8] RequestLoggerMiddleware - ❌ 收不到最终错误
  ↓
AI 调用
```

**解决方案**（使用空中间件建立边界）：
```
[8] RequestLoggerMiddleware - ✅ 在 retryWhen() 外部，能接收最终错误
  ↓
[9] RetryBoundaryMiddleware - 边界分隔（空操作）
  ↓
[10] RetryMiddleware - retryWhen() 只影响内层
  ↓
AI 调用
```

## 设计方案

### 方案对比

| 方案 | 优点 | 缺点 | 最终选择 |
|------|------|------|----------|
| **使用 `.doFinally()`** | 最可靠，任何情况都能触发 | 无法区分成功/失败/取消，需要额外判断 | ❌ |
| **调整优先级** | 代码简洁，语义清晰 | 会影响到其他用户自定义中间件 | ❌ |
| **添加空中间件** | 不影响其他组件，隔离性好 | 需要额外的类和配置 | ✅ |

### 最终方案：空中间件

创建一个 `RetryBoundaryMiddleware`，它**不做任何事情**，只是作为边界存在：

```java
public class RetryBoundaryMiddleware implements Middleware, StreamMiddleware {
    
    @Override
    public int getPriority() {
        return MiddlewarePriority.RETRY_BOUNDARY;  // 9
    }

    @Override
    public Mono<ChatMessage> handle(MiddlewareContext context, MiddlewareChain chain) {
        // 空操作，直接传递
        return chain.next(context);
    }

    @Override
    public Flux<StreamChunk> handleStream(MiddlewareContext context, StreamMiddlewareChain chain) {
        // 空操作，直接传递
        return chain.next(context);
    }
}
```

## 优先级设计

```java
public class MiddlewarePriority {
    public static final int REQUEST_LOGGER = 8;    // 最外层
    public static final int RETRY_BOUNDARY = 9;    // 边界分隔
    public static final int RETRY = 10;            // 重试逻辑
    public static final int UNIFIED_LOGGING = 90;  // 最内层
    
    public static final int USER_DEFAULT = 100;    // 用户自定义起始值
}
```

### 执行顺序

**普通对话 (Mono)**：
```
请求 → [8] RequestLogger → [9] Boundary → [10] Retry → [90] UnifiedLogging → AI 调用
                                                   ↓ 重试
                                            [10] Retry → [90] UnifiedLogging → AI 调用
响应 ← [8] RequestLogger ← [9] Boundary ← [10] Retry ← [90] UnifiedLogging ← AI 响应
```

**流式对话 (Flux)**：
```
请求 → [8] RequestLogger → [9] Boundary → [10] Retry → [90] UnifiedLogging → AI 流式调用
chunk ← [8] RequestLogger ← [9] Boundary ← [10] Retry ← [90] UnifiedLogging ← AI chunk
chunk ← [8] RequestLogger ← [9] Boundary ← [10] Retry ← [90] UnifiedLogging ← AI chunk
完成 ← [8] RequestLogger ← [9] Boundary ← [10] Retry ← [90] UnifiedLogging ← AI 完成
```

## 错误信号传播

### 成功场景
```
AI 调用成功
  ↓
UnifiedLogging.doOnSuccess() ✅
  ↓
RetryMiddleware (不触发重试)
  ↓
RetryBoundaryMiddleware (透传)
  ↓
RequestLoggerMiddleware.doOnSuccess() ✅
```

### 失败并重试场景
```
AI 调用失败 (第1次)
  ↓
UnifiedLogging.doOnError() ✅ 记录第1次失败
  ↓
RetryMiddleware.retryWhen() 捕获错误并重试
  ↓
AI 调用失败 (第2次)
  ↓
UnifiedLogging.doOnError() ✅ 记录第2次失败
  ↓
RetryMiddleware.retryWhen() 捕获错误并重试
  ↓
AI 调用成功 (第3次)
  ↓
UnifiedLogging.doOnSuccess() ✅ 记录第3次成功
  ↓
RetryMiddleware 返回成功结果
  ↓
RetryBoundaryMiddleware (透传)
  ↓
RequestLoggerMiddleware.doOnSuccess() ✅ 记录最终成功
```

### 失败并耗尽重试场景
```
AI 调用失败 (第1次)
  ↓
UnifiedLogging.doOnError() ✅
  ↓
RetryMiddleware.retryWhen() 重试
  ↓
AI 调用失败 (第2次)
  ↓
UnifiedLogging.doOnError() ✅
  ↓
RetryMiddleware.retryWhen() 重试
  ↓
AI 调用失败 (第3次)
  ↓
UnifiedLogging.doOnError() ✅
  ↓
RetryMiddleware 耗尽重试，向外传播错误 ❌
  ↓
RetryBoundaryMiddleware (透传错误)
  ↓
RequestLoggerMiddleware.doOnError() ✅ 接收到最终错误！
```

## 为什么这个方案有效？

### Reactor 错误传播机制

在 Reactor 中，`.retryWhen()` 的工作原理：

```java
// RetryMiddleware 内部
return next.proceed(context)
    .retryWhen(retrySpec);
    // ↑ 这里创建了一个"重试边界"
    // 内部的错误会被捕获并重新订阅
    // 只有耗尽重试后，错误才会向外传播
```

### 空中间件的作用

`RetryBoundaryMiddleware` 虽然是空操作，但它在中间件链中的**位置**很关键：

```java
// 中间件管理器注册顺序
manager.use(requestLoggerMiddleware);    // 优先级 8
manager.use(retryBoundaryMiddleware);    // 优先级 9 - 边界！
manager.use(retryMiddleware);            // 优先级 10
```

这样，`RequestLoggerMiddleware` 就在 `RetryMiddleware.retryWhen()` 的**外部**，能够接收到最终的错误或成功信号。

## 配置示例

### 自动配置

在 `LightAiAutoConfiguration` 中自动注册：

```java
@Bean
@ConditionalOnMissingBean
public RetryBoundaryMiddleware retryBoundaryMiddleware() {
    return new RetryBoundaryMiddleware();
}

@Bean
@ConditionalOnMissingBean
public MiddlewareManager<ChatMessage> middlewareManager(
        RequestLoggerMiddleware requestLoggerMiddleware,
        RetryBoundaryMiddleware retryBoundaryMiddleware,  // 注入边界中间件
        RetryMiddleware<ChatMessage> retryMiddleware) {
    
    MiddlewareManager<ChatMessage> manager = new MiddlewareManager<>();
    
    // 按优先级顺序注册
    manager.use(requestLoggerMiddleware);    // 8
    manager.use(retryBoundaryMiddleware);    // 9 - 边界
    manager.use(retryMiddleware);            // 10
    
    return manager;
}
```

### 用户自定义中间件

用户可以安全地在任何优先级添加自己的中间件，不受影响：

```java
@Component
public class MyCustomMiddleware implements Middleware<ChatMessage> {
    
    @Override
    public int getPriority() {
        return 100;  // 用户自定义优先级
    }
    
    @Override
    public Mono<ChatMessage> execute(MiddlewareContext context, MiddlewareChain<ChatMessage> next) {
        // 自定义逻辑
        return next.proceed(context);
    }
}
```

## 总结

### 优势

1. ✅ **不影响其他组件**：空中间件只影响自己和内层，不改变外层行为
2. ✅ **语义清晰**：明确表示"这里是重试边界"
3. ✅ **易于理解**：通过名称就能理解其作用
4. ✅ **易于扩展**：如果将来需要在边界处添加逻辑，可以直接修改
5. ✅ **隔离性好**：用户自定义中间件不会受到影响

### 关键要点

- `RetryBoundaryMiddleware` 是一个**空操作**中间件
- 它的作用是建立**优先级边界**，确保 `RequestLoggerMiddleware` 在 `RetryMiddleware` 的外层
- 这样可以让 `RequestLoggerMiddleware` 正确接收到 Reactor 流的最终错误或成功信号
- 不会影响其他用户自定义的中间件

## 参考资料

- [Reactor 错误处理文档](https://projectreactor.io/docs/core/release/reference/#error.handling)
- [retryWhen 操作符说明](https://projectreactor.io/docs/core/release/reference/#_retrying)
- [doOnError vs doFinally](https://projectreactor.io/docs/core/release/reference/#_sideeffects)
