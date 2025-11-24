# StreamChunk OpenAI 格式迁移指南

## 迁移概述

已将 `StreamChunk` 从自定义格式迁移到完全兼容 OpenAI 的 `ChatCompletionChunk` 格式。

## 新的 OpenAI 兼容格式

### 完整结构示例

```json
{
  "id": "chatcmpl-123",
  "object": "chat.completion.chunk",
  "created": 1677652288,
  "model": "gpt-3.5-turbo",
  "system_fingerprint": "fp_44709d6fcb",
  "choices": [
    {
      "index": 0,
      "delta": {
        "role": "assistant",
        "content": "你好"
      },
      "logprobs": null,
      "finish_reason": null
    }
  ]
}
```

### 最后一块（包含 finish_reason）

```json
{
  "id": "chatcmpl-123",
  "object": "chat.completion.chunk",
  "created": 1677652288,
  "model": "gpt-3.5-turbo",
  "choices": [
    {
      "index": 0,
      "delta": {},
      "logprobs": null,
      "finish_reason": "stop"
    }
  ],
  "usage": {
    "prompt_tokens": 10,
    "completion_tokens": 20,
    "total_tokens": 30
  }
}
```

### o1/o3 模型（包含推理）

```json
{
  "id": "chatcmpl-123",
  "object": "chat.completion.chunk",
  "created": 1677652288,
  "model": "o1-preview",
  "choices": [
    {
      "index": 0,
      "delta": {
        "reasoning": "让我思考一下..."
      },
      "finish_reason": null
    }
  ]
}
```

## 字段映射对照表

| 旧格式字段 | 新格式字段 | 说明 |
|-----------|-----------|------|
| `content` | `choices[0].delta.content` | 内容移到 delta 对象中 |
| `reasoning` | `choices[0].delta.reasoning` | 推理内容（扩展字段） |
| `reasoningBlock` | - | 通过 `delta.reasoning` 是否存在判断 |
| `index` | `choices[0].index` | 选择索引 |
| `finishReason` | `choices[0].finish_reason` | 完成原因 |
| `isLast` | - | 通过 `finish_reason` 是否存在判断 |
| `metadata` | - | 移除，使用标准字段 |
| - | `id` | 新增：唯一标识符 |
| - | `object` | 新增：固定为 "chat.completion.chunk" |
| - | `created` | 新增：Unix 时间戳 |
| - | `model` | 新增：模型名称 |
| - | `usage` | 新增：token 使用情况 |

## 代码迁移示例

### 旧代码（自定义格式）

```java
// 创建内容块
StreamChunk chunk = StreamChunk.builder()
    .content("你好")
    .reasoningBlock(false)
    .index(0)
    .isLast(false)
    .build();

// 创建推理块
StreamChunk reasoningChunk = StreamChunk.builder()
    .reasoning("思考中...")
    .reasoningBlock(true)
    .index(0)
    .build();

// 创建完成块
StreamChunk doneChunk = StreamChunk.builder()
    .finishReason("stop")
    .isLast(true)
    .build();
```

### 新代码（OpenAI 格式）

```java
// 创建内容块
StreamChunk chunk = StreamChunk.content(
    "chatcmpl-123",  // id
    "gpt-3.5-turbo", // model
    "你好",          // content
    0                // index
);

// 创建推理块
StreamChunk reasoningChunk = StreamChunk.reasoning(
    "chatcmpl-123",  // id
    "o1-preview",    // model
    "思考中...",     // reasoning
    0                // index
);

// 创建完成块
StreamChunk doneChunk = StreamChunk.done(
    "chatcmpl-123",  // id
    "gpt-3.5-turbo", // model
    "stop",          // finish_reason
    usage            // usage (可选)
);
```

## 辅助方法保持兼容

为了向后兼容，保留了以下便捷方法：

```java
// 判断是否有内容
boolean hasContent = chunk.hasContent();

// 获取内容
String content = chunk.getContent();

// 获取推理内容
String reasoning = chunk.getReasoning();

// 获取完成原因
String finishReason = chunk.getFinishReason();

// 是否为最后一块
boolean isLast = chunk.isLast();

// 是否为推理块
boolean isReasoningBlock = chunk.isReasoningBlock();
```

## SpringAIEngine 的变化

### 旧实现

```java
StreamChunk chunk = StreamChunk.builder()
    .content(content)
    .reasoningBlock(false)
    .index(index)
    .isLast(false)
    .metadata(metadata)
    .build();
```

### 新实现

```java
String streamId = "chatcmpl-" + UUID.randomUUID().toString().substring(0, 8);
String modelName = request.getModel() != null ? request.getModel() : "unknown";

StreamChunk chunk = StreamChunk.content(
    streamId,
    modelName,
    delta,  // 只包含增量内容
    index
);
```

## JSON 序列化示例

### 使用 Jackson 序列化

```java
ObjectMapper mapper = new ObjectMapper();
String json = mapper.writeValueAsString(chunk);
```

输出：
```json
{
  "id": "chatcmpl-abc123",
  "object": "chat.completion.chunk",
  "created": 1677652288,
  "model": "gpt-3.5-turbo",
  "choices": [
    {
      "index": 0,
      "delta": {
        "content": "你好"
      },
      "finish_reason": null
    }
  ]
}
```

## SSE 格式输出

```java
@GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
public Flux<ServerSentEvent<StreamChunk>> stream() {
    return aiEngine.chatStream(request)
        .map(chunk -> ServerSentEvent.<StreamChunk>builder()
            .data(chunk)
            .build());
}
```

输出：
```
data: {"id":"chatcmpl-123","object":"chat.completion.chunk",...}

data: {"id":"chatcmpl-123","object":"chat.completion.chunk",...}

data: [DONE]
```

## 前端处理示例

### JavaScript/TypeScript

```typescript
interface StreamChunk {
  id: string;
  object: string;
  created: number;
  model: string;
  choices: Array<{
    index: number;
    delta: {
      role?: string;
      content?: string;
      reasoning?: string;
    };
    finish_reason?: string;
  }>;
  usage?: {
    prompt_tokens: number;
    completion_tokens: number;
    total_tokens: number;
  };
}

// 处理流式响应
const eventSource = new EventSource('/api/chat/stream');
let fullText = '';

eventSource.onmessage = (event) => {
  const chunk: StreamChunk = JSON.parse(event.data);
  
  if (chunk.choices && chunk.choices.length > 0) {
    const delta = chunk.choices[0].delta;
    
    if (delta.content) {
      fullText += delta.content;
      console.log('当前内容:', fullText);
    }
    
    if (delta.reasoning) {
      console.log('推理:', delta.reasoning);
    }
    
    if (chunk.choices[0].finish_reason) {
      console.log('完成:', chunk.choices[0].finish_reason);
      eventSource.close();
    }
  }
};
```

## 兼容性说明

### 完全兼容 OpenAI

- ✅ 字段名称一致
- ✅ 字段类型一致
- ✅ JSON 结构一致
- ✅ 可直接替换 OpenAI SDK

### 扩展支持

- ✅ `delta.reasoning` - 支持 o1/o3 推理模型
- ✅ 向后兼容的辅助方法
- ✅ 支持自定义字段（通过 metadata）

## 测试建议

### 单元测试

```java
@Test
void testStreamChunkFormat() {
    StreamChunk chunk = StreamChunk.content(
        "chatcmpl-123",
        "gpt-3.5-turbo",
        "Hello",
        0
    );
    
    assertEquals("chatcmpl-123", chunk.getId());
    assertEquals("chat.completion.chunk", chunk.getObject());
    assertEquals("gpt-3.5-turbo", chunk.getModel());
    assertEquals("Hello", chunk.getContent());
    assertFalse(chunk.isLast());
}

@Test
void testStreamChunkDone() {
    StreamChunk chunk = StreamChunk.done(
        "chatcmpl-123",
        "gpt-3.5-turbo",
        "stop",
        null
    );
    
    assertEquals("stop", chunk.getFinishReason());
    assertTrue(chunk.isLast());
}
```

### 集成测试

```java
@Test
void testStreamResponse() {
    Flux<StreamChunk> stream = aiClient.chatStream(request);
    
    StepVerifier.create(stream)
        .assertNext(chunk -> {
            assertNotNull(chunk.getId());
            assertEquals("chat.completion.chunk", chunk.getObject());
        })
        .expectNextMatches(StreamChunk::hasContent)
        .expectNextMatches(StreamChunk::isLast)
        .verifyComplete();
}
```

## 迁移检查清单

- [x] 更新 `StreamChunk` 类结构
- [x] 添加 OpenAI 标准字段
- [x] 实现便捷构建方法
- [x] 更新 `SpringAIEngine` 实现
- [x] 保持向后兼容的辅助方法
- [ ] 更新中间件以使用新格式
- [ ] 更新文档和示例
- [ ] 添加单元测试
- [ ] 添加集成测试

## 总结

新的 OpenAI 兼容格式提供了：

1. **标准化**：完全兼容 OpenAI API 规范
2. **可移植性**：可直接替换 OpenAI SDK
3. **扩展性**：支持 o1/o3 等新模型特性
4. **兼容性**：保留了向后兼容的辅助方法
5. **类型安全**：使用嵌套类提供强类型支持

现在你的 Spring Boot Starter 可以无缝对接所有兼容 OpenAI 格式的前端库和工具！
