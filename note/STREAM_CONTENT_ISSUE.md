# 流式响应内容截断问题分析与解决方案

## 问题描述

流式响应和非流式响应返回的内容不完整，像是被截断了。

## 问题根源

### Spring AI 流式响应的工作原理

Spring AI 的流式响应中，**每个 `ChatResponse` 只包含一个增量文本片段（delta）**，而不是完整的累积文本。

```java
// 流式响应示例
ChatResponse 1: { content: "你" }
ChatResponse 2: { content: "好" }
ChatResponse 3: { content: "世" }
ChatResponse 4: { content: "界" }
```

### 当前代码的问题

在 [`SpringAIEngine.java:100-163`](../light-ai-core/src/main/java/cn/lightr/ai/core/engine/springai/SpringAIEngine.java:100) 中：

```java
return chatClient.prompt(prompt).stream().chatResponse()
    .concatMap(chatResponse -> {
        var output = result.getOutput();
        String content = output.getText();  // ❌ 只获取当前片段
        
        // 每次都创建新的 StreamChunk
        StreamChunk chunk = StreamChunk.builder()
            .content(content != null ? content : "")  // ❌ 只包含单个字符
            .build();
        return Flux.just(chunk);
    });
```

**问题**：
- 每个 `ChatResponse` 只返回一个字符或词
- 没有累积文本
- 前端收到的是单个片段，而不是完整文本

## 解决方案对比

### 方案 1：直接返回片段（推荐）✅

**理念**：流式响应本就应该逐片段发送，前端负责累积显示。

```java
return chatClient.prompt(prompt).stream().chatResponse()
    .concatMap(chatResponse -> {
        var result = chatResponse.getResult();
        if (result == null || result.getOutput() == null) {
            return Flux.empty();
        }
        
        var output = result.getOutput();
        String delta = output.getText();  // 获取当前片段
        
        // ✅ 直接返回片段，让前端累积
        if (delta != null && !delta.isEmpty()) {
            StreamChunk chunk = StreamChunk.builder()
                .content(delta)  // 只包含当前片段
                .reasoningBlock(false)
                .index(chunkIndex.getAndIncrement())
                .isLast(false)
                .build();
            return Flux.just(chunk);
        }
        return Flux.empty();
    })
    .concatWith(Flux.defer(() -> {
        // 结束标记
        StreamChunk doneChunk = StreamChunk.builder()
            .finishReason("stop")
            .isLast(true)
            .index(chunkIndex.get())
            .build();
        return Flux.just(doneChunk);
    }));
```

**优点**：
- ✅ 符合流式响应的设计理念
- ✅ 性能最优（无需服务端累积）
- ✅ 实时性最好（即时发送）
- ✅ 内存占用小

**前端处理**：
```javascript
let fullText = '';
streamChunks.forEach(chunk => {
    if (chunk.content) {
        fullText += chunk.content;  // 前端累积
        displayText(fullText);      // 显示完整文本
    }
});
```

### 方案 2：服务端累积（不推荐）❌

```java
AtomicReference<StringBuilder> accumulated = new AtomicReference<>(new StringBuilder());

return chatClient.prompt(prompt).stream().chatResponse()
    .concatMap(chatResponse -> {
        var output = chatResponse.getResult().getOutput();
        String delta = output.getText();
        
        // ❌ 服务端累积
        if (delta != null) {
            accumulated.get().append(delta);
        }
        
        StreamChunk chunk = StreamChunk.builder()
            .content(accumulated.get().toString())  // 发送累积文本
            .build();
        return Flux.just(chunk);
    });
```

**缺点**：
- ❌ 违背流式响应理念
- ❌ 内存占用高（服务端保存完整文本）
- ❌ 网络传输浪费（重复发送相同内容）
- ❌ 性能差

## 非流式响应的问题

非流式响应应该返回完整内容，检查代码：

```java
@Override
public Mono<ChatMessage> chat(EngineChatRequest request) {
    return Mono.defer(() -> {
        // ...
        return Mono.fromCallable(() -> chatClient.prompt(prompt).call().chatResponse())
            .map(this::convertToChatMessage);  // ✅ 这里应该是完整内容
    });
}

private ChatMessage convertToChatMessage(ChatResponse response) {
    return ChatMessage.builder()
        .content(response.getResult().getOutput().getText())  // ✅ 完整文本
        .build();
}
```

非流式响应的 `getText()` 应该返回完整文本。如果截断，可能是：
1. **API 配置问题**：`max_tokens` 设置过小
2. **网络问题**：响应被截断
3. **Spring AI 配置问题**：默认限制

## 推荐的完整实现

```java
@Override
public Flux<StreamChunk> chatStream(EngineChatRequest request) {
    return Flux.defer(() -> {
        try {
            List<Message> messages = convertToSpringAIMessages(request);
            ChatOptions runtimeOptions = chatOptionsBuilder.buildChatOptions(chatModel, request);
            Prompt prompt = new Prompt(messages, runtimeOptions);
            
            AtomicInteger chunkIndex = new AtomicInteger(0);
            
            return chatClient.prompt(prompt).stream().chatResponse()
                .concatMap(chatResponse -> {
                    var result = chatResponse.getResult();
                    if (result == null || result.getOutput() == null) {
                        return Flux.empty();
                    }
                    
                    var output = result.getOutput();
                    String delta = output.getText();  // 当前片段
                    
                    // 跳过空片段
                    if (delta == null || delta.isEmpty()) {
                        return Flux.empty();
                    }
                    
                    // 检查推理内容（o1/o3 模型）
                    Object metadata = output.getMetadata();
                    String reasoning = extractReasoning(metadata);
                    
                    if (reasoning != null && !reasoning.isEmpty()) {
                        // 返回推理块 + 内容块
                        return Flux.just(
                            StreamChunk.builder()
                                .reasoning(reasoning)
                                .reasoningBlock(true)
                                .index(chunkIndex.getAndIncrement())
                                .isLast(false)
                                .metadata(metadata)
                                .build(),
                            StreamChunk.builder()
                                .content(delta)
                                .reasoningBlock(false)
                                .index(chunkIndex.getAndIncrement())
                                .isLast(false)
                                .metadata(metadata)
                                .build()
                        );
                    } else {
                        // 只返回内容块
                        return Flux.just(
                            StreamChunk.builder()
                                .content(delta)
                                .reasoningBlock(false)
                                .index(chunkIndex.getAndIncrement())
                                .isLast(false)
                                .metadata(metadata)
                                .build()
                        );
                    }
                })
                .concatWith(Flux.defer(() -> {
                    // 结束标记
                    return Flux.just(
                        StreamChunk.builder()
                            .finishReason("stop")
                            .isLast(true)
                            .index(chunkIndex.get())
                            .build()
                    );
                }));
                
        } catch (Exception e) {
            log.error("Spring AI stream error", e);
            return Flux.error(e);
        }
    });
}

private String extractReasoning(Object metadata) {
    if (metadata instanceof java.util.Map) {
        @SuppressWarnings("unchecked")
        var metadataMap = (java.util.Map<String, Object>) metadata;
        Object reasoningObj = metadataMap.get("reasoning");
        if (reasoningObj != null) {
            return reasoningObj.toString();
        }
    }
    return null;
}
```

## 前端处理示例

```javascript
// React 示例
const [fullText, setFullText] = useState('');
const [reasoning, setReasoning] = useState('');

useEffect(() => {
    const eventSource = new EventSource('/api/chat/stream');
    
    eventSource.onmessage = (event) => {
        const chunk = JSON.parse(event.data);
        
        if (chunk.reasoningBlock) {
            // 累积推理内容
            setReasoning(prev => prev + chunk.reasoning);
        } else if (chunk.content) {
            // 累积回答内容
            setFullText(prev => prev + chunk.content);
        }
        
        if (chunk.isLast) {
            eventSource.close();
        }
    };
    
    return () => eventSource.close();
}, []);
```

## 调试建议

### 1. 添加详细日志

```java
.concatMap(chatResponse -> {
    var output = result.getOutput();
    String delta = output.getText();
    
    log.debug("Received chunk: '{}', length: {}", delta, delta != null ? delta.length() : 0);
    
    // ...
})
```

### 2. 检查 API 配置

```yaml
spring:
  ai:
    openai:
      api-key: ${OPENAI_API_KEY}
      chat:
        options:
          model: gpt-3.5-turbo
          max-tokens: 2000  # 确保足够大
          temperature: 0.7
```

### 3. 测试完整流程

```java
@Test
void testStreamResponse() {
    Flux<StreamChunk> stream = aiEngine.chatStream(request);
    
    StringBuilder fullText = new StringBuilder();
    
    stream.subscribe(
        chunk -> {
            if (chunk.getContent() != null) {
                fullText.append(chunk.getContent());
                System.out.print(chunk.getContent());  // 实时打印
            }
        },
        error -> System.err.println("Error: " + error),
        () -> System.out.println("\nComplete: " + fullText.toString())
    );
}
```

## 总结

**流式响应的正确理解**：
- 服务端发送**增量片段**（delta）
- 前端负责**累积显示**
- 每个 `StreamChunk` 只包含当前片段
- 这是流式响应的标准做法

**如果内容仍然截断，检查**：
1. ✅ `max_tokens` 配置
2. ✅ 网络超时设置
3. ✅ Spring AI 版本兼容性
4. ✅ API Key 权限
5. ✅ 前端是否正确累积
