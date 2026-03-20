# Light AI Chat Memory

AI Chat Memory module with multiple storage backends for managing conversation history.

## Features

- **Multiple Storage Backends**: In-memory, File, JDBC, Redis
- **Automatic History Management**: Middleware automatically loads and saves conversation history
- **Thinking Content Support**: Stores AI reasoning/thinking content for frontend display
- **Logical Deletion**: JDBC storage uses logical deletion for better performance
- **History Limiting**: Configurable message count and token limits
- **Failure Degradation**: Configurable failure modes (fail-fast, fail-silent, fallback-memory)
- **Seamless Integration**: Works with existing LightAIClient without breaking changes
- **Helper Utility**: Static `ChatMemoryHelper` for easy external access

## Quick Start

### 1. Add Dependency

```xml
<dependency>
    <groupId>cn.lightr.ai</groupId>
    <artifactId>light-ai-chat-memory</artifactId>
</dependency>
```

### 2. Configure Storage Backend

#### In-Memory (Default)

```yaml
lightr:
  ai:
    chat:
      memory:
        enabled: true
        storage-type: IN_MEMORY
        max-messages: 100
        max-tokens: 4000
```

#### File-Based Storage

```yaml
lightr:
  ai:
    chat:
      memory:
        enabled: true
        storage-type: FILE
        file-storage:
          directory: ./chat-memory
          format: json
```

#### JDBC Storage

Configure:

```yaml
lightr:
  ai:
    chat:
      memory:
        enabled: true
        storage-type: JDBC

spring:
  datasource:
    url: jdbc:mysql://localhost:3306/chatdb
    username: root
    password: password
```

**Database Schema**:

```sql
CREATE TABLE IF NOT EXISTS ai_chat_context (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    conversation_id VARCHAR(255) NOT NULL,
    content TEXT NOT NULL,
    type VARCHAR(50) NOT NULL,
    thinking TEXT,
    deleted TINYINT(1) NOT NULL DEFAULT 0,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_conversation_id (conversation_id),
    INDEX idx_deleted (deleted)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
```

**Features**:
- Auto-increment ID for correct ordering
- `thinking` column stores AI reasoning content
- Logical deletion (`deleted` column) for performance

#### Redis Storage

Add Redis dependency:

```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-data-redis</artifactId>
</dependency>
```

Configure:

```yaml
lightr:
  ai:
    chat:
      memory:
        enabled: true
        storage-type: REDIS

spring:
  data:
    redis:
      host: localhost
      port: 6379
```

### 3. Use in Code

```java
@Autowired
private LightAIClient aiClient;

// Simple usage - just provide conversationId
ChatRequest request = ChatRequest.builder()
    .providerId("openai")
    .conversationId("user123-session456")  // Required for memory
    .messages(List.of(ReqMessage.user("Hello, how are you?")))
    .build();

Mono<ChatMessage> response = aiClient.chat(request);
```

## Configuration Options

### Basic Configuration

```yaml
lightr:
  ai:
    chat:
      memory:
        enabled: true                    # Enable chat memory
        storage-type: IN_MEMORY          # Storage backend type
        max-messages: 100                # Maximum messages to keep
        max-tokens: 4000                 # Maximum tokens to keep
        strategy: KEEP_RECENT            # Retention strategy
        failure-mode: FAIL_SILENT        # Failure handling mode
```

### Storage Types

- `IN_MEMORY`: Default, no external dependencies
- `FILE`: JSON file storage
- `JDBC`: Database storage (MySQL, PostgreSQL, etc.)
- `REDIS`: Redis storage

### Retention Strategies

- `KEEP_RECENT`: Keep most recent N messages
- `KEEP_SYSTEM_AND_RECENT`: Keep system messages + most recent N user/assistant messages

### Failure Modes

- `FAIL_FAST`: Throw exception on storage failure
- `FAIL_SILENT`: Log error but continue processing
- `FALLBACK_MEMORY`: Fallback to in-memory storage on failure

### Concurrency Control (Optional)

Requires Redis:

```yaml
lightr:
  ai:
    chat:
      memory:
        concurrency-control:
          enabled: true              # Enable distributed locking
          lock-timeout: 30s          # Lock timeout duration
          lock-key-prefix: "chat:memory:lock:"
```

## Advanced Usage

### Helper Utility (Recommended for External Access)

Use `ChatMemoryHelper` for convenient static access:

```java
import cn.lightr.ai.memory.util.ChatMemoryHelper;
import cn.lightr.ai.memory.model.ChatMessageRecord;

// Async methods (recommended, reactive)
ChatMemoryHelper.getHistory("conv-123")
    .subscribe(messages -> { ... });

ChatMemoryHelper.getHistoryRecords("conv-123")  // Includes thinking content
    .subscribe(records -> { ... });

ChatMemoryHelper.clearHistory("conv-123")
    .subscribe();

ChatMemoryHelper.deleteConversation("conv-123")
    .subscribe();

ChatMemoryHelper.getConversationIds()
    .subscribe(ids -> { ... });

// Sync methods (blocking)
List<Message> messages = ChatMemoryHelper.getHistorySync("conv-123");
List<ChatMessageRecord> records = ChatMemoryHelper.getHistoryRecordsSync("conv-123");
ChatMemoryHelper.clearHistorySync("conv-123");
List<String> ids = ChatMemoryHelper.getConversationIdsSync();
```

### Explicit API (Service Injection)

```java
@Autowired
private ChatMemoryService memoryService;

// Get conversation history (without thinking content, for AI context)
Mono<List<Message>> history = memoryService.getHistory("conversation-id");

// Get conversation history records (with thinking content, for frontend display)
Mono<List<ChatMessageRecord>> records = memoryService.getHistoryRecords("conversation-id");

// Clear conversation history (logical delete for JDBC)
Mono<Void> clear = memoryService.clearHistory("conversation-id");

// Delete conversation (logical delete for JDBC)
Mono<Void> delete = memoryService.deleteConversation("conversation-id");

// Get all conversation IDs
Mono<List<String>> ids = memoryService.getConversationIds();
```

### Streaming Support

Chat memory works automatically with streaming:

```java
Flux<StreamChunk> stream = aiClient.chatStream(
    ChatRequest.builder()
        .providerId("openai")
        .conversationId("user123-session456")
        .messages(List.of(ReqMessage.user("Tell me a story")))
        .build()
);
```

## How It Works

1. **Before Request**: Middleware loads conversation history and prepends to current messages
2. **During Request**: AI processes complete context (history + new messages)
3. **After Response**: Middleware saves new user message and AI response to history

## Best Practices

1. **Use Stable Conversation IDs**: Use business-level identifiers (e.g., `userId-sessionId`)
2. **Configure Limits**: Set appropriate `max-messages` and `max-tokens` to control costs
3. **Choose Right Storage**:
   - Development: `IN_MEMORY`
   - Production: `JDBC` or `REDIS`
4. **Handle Failures**: Configure `failure-mode` based on your requirements
5. **Monitor History Size**: Regularly check conversation history sizes

## Migration Guide

### From No Memory to Chat Memory

1. Add dependency
2. Add configuration
3. Add `conversationId` to ChatRequest
4. No other code changes needed!

### Storage Backend Migration

To migrate between storage backends:

1. Export conversations from old backend (use explicit API)
2. Change configuration to new backend
3. Import conversations to new backend
4. Restart application

## Troubleshooting

### Memory Not Working

- Check `lightr.ai.chat.memory.enabled=true`
- Verify `conversationId` is provided in ChatRequest
- Check logs for middleware registration

### Storage Errors

- Verify storage backend dependencies are present
- Check connection configuration (JDBC, Redis)
- Review `failure-mode` setting

### History Too Large

- Reduce `max-messages` or `max-tokens`
- Use `KEEP_SYSTEM_AND_RECENT` strategy
- Consider implementing conversation archiving

## License

Same as Light AI Core
