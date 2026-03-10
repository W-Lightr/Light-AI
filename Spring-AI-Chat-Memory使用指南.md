# Spring AI Chat Memory 使用指南

> 基于 Spring AI 官方文档整理：<https://docs.spring.io/spring-ai/reference/api/chat-memory.html>

## 1. Chat Memory 概念与架构

大模型本身是无状态的，不会自动记住前文。`ChatMemory` 用于在多轮对话中保留“当前上下文所需的信息”。

需要区分两个概念：

- **Chat Memory**：给模型下一轮推理用的上下文子集。
- **Chat History**：完整会话记录（审计/追溯用）。

Spring AI 的核心抽象：

- `ChatMemory`：定义“保留什么、保留多少、何时移除”。
- `ChatMemoryRepository`：只负责“存取消息”。

典型分层：

1. 应用通过 `ChatClient` 或 `ChatModel` 发起对话。
2. `ChatMemory` 按策略读取/裁剪上下文。
3. `ChatMemoryRepository` 将消息持久化到具体存储。

## 2. 快速开始

Spring AI 默认会自动装配：

- `ChatMemory`: `MessageWindowChatMemory`
- `ChatMemoryRepository`: `InMemoryChatMemoryRepository`（若项目中已有 Cassandra/JDBC/Neo4j 等仓库实现，则优先使用已有实现）

```java
@Autowired
ChatMemory chatMemory;
```

手动构建一个窗口内存：

```java
ChatMemory memory = MessageWindowChatMemory.builder()
    .maxMessages(10)
    .build();
```

## 3. 内存类型（Memory Types）详解

### 3.1 MessageWindowChatMemory（内置默认）

- 维护一个“消息窗口”，只保留最近 N 条消息。
- 超出窗口大小后，旧消息被移除。
- **系统消息（System Message）会被保留**。
- 默认窗口大小：`20`。

适用场景：

- 大多数通用多轮对话。
- 需要控制 token 成本与响应时延。

## 4. 存储实现（Memory Storage）详解

Spring AI 通过 `ChatMemoryRepository` 提供可插拔存储。

### 4.1 In-Memory Repository

- 实现：`InMemoryChatMemoryRepository`
- 存储介质：进程内 `ConcurrentHashMap`
- 特点：零依赖、启动快、重启丢失。

```java
ChatMemoryRepository repository = new InMemoryChatMemoryRepository();
```

### 4.2 JDBC Repository

- 实现：`JdbcChatMemoryRepository`
- 适合关系型数据库持久化。
- 支持方言：PostgreSQL、MySQL/MariaDB、SQL Server、HSQLDB、Oracle。

依赖：

```xml
<dependency>
  <groupId>org.springframework.ai</groupId>
  <artifactId>spring-ai-starter-model-chat-memory-repository-jdbc</artifactId>
</dependency>
```

手动构建：

```java
ChatMemoryRepository repository = JdbcChatMemoryRepository.builder()
    .jdbcTemplate(jdbcTemplate)
    .dialect(new PostgresChatMemoryRepositoryDialect())
    .build();

ChatMemory chatMemory = MessageWindowChatMemory.builder()
    .chatMemoryRepository(repository)
    .maxMessages(10)
    .build();
```

配置项：

- `spring.ai.chat.memory.repository.jdbc.initialize-schema`：`embedded|always|never`，默认 `embedded`
- `spring.ai.chat.memory.repository.jdbc.schema`：初始化脚本路径
- `spring.ai.chat.memory.repository.jdbc.platform`：脚本平台占位符

### 4.3 Cassandra Repository

- 实现：`CassandraChatMemoryRepository`
- 适合高可用、可扩展、支持 TTL 的场景。
- 官方说明其时间序列模型便于治理和审计。

依赖：

```xml
<dependency>
  <groupId>org.springframework.ai</groupId>
  <artifactId>spring-ai-starter-model-chat-memory-repository-cassandra</artifactId>
</dependency>
```

手动构建：

```java
ChatMemoryRepository repository = CassandraChatMemoryRepository
    .create(CassandraChatMemoryRepositoryConfig.builder().withCqlSession(cqlSession));

ChatMemory chatMemory = MessageWindowChatMemory.builder()
    .chatMemoryRepository(repository)
    .maxMessages(10)
    .build();
```

常见配置项：

- `spring.cassandra.contact-points`
- `spring.cassandra.port`
- `spring.cassandra.local-datacenter`
- `spring.ai.chat.memory.cassandra.time-to-live`
- `spring.ai.chat.memory.cassandra.keyspace`
- `spring.ai.chat.memory.cassandra.messages-column`
- `spring.ai.chat.memory.cassandra.table`
- `spring.ai.chat.memory.cassandra.initialize-schema`

### 4.4 Neo4j Repository

- 实现：`Neo4jChatMemoryRepository`
- 以图模型存储会话与消息关系。

依赖：

```xml
<dependency>
  <groupId>org.springframework.ai</groupId>
  <artifactId>spring-ai-starter-model-chat-memory-repository-neo4j</artifactId>
</dependency>
```

手动构建：

```java
ChatMemoryRepository repository = Neo4jChatMemoryRepository.builder()
    .driver(driver)
    .build();
```

配置项（标签命名）：

- `spring.ai.chat.memory.repository.neo4j.sessionLabel`
- `spring.ai.chat.memory.repository.neo4j.messageLabel`
- `spring.ai.chat.memory.repository.neo4j.toolCallLabel`
- `spring.ai.chat.memory.repository.neo4j.metadataLabel`
- `spring.ai.chat.memory.repository.neo4j.toolResponseLabel`
- `spring.ai.chat.memory.repository.neo4j.mediaLabel`

### 4.5 Cosmos DB Repository

- 实现：`CosmosDBChatMemoryRepository`
- 面向 Azure Cosmos DB NoSQL，默认使用 `conversationId` 作为分区键。

依赖：

```xml
<dependency>
  <groupId>org.springframework.ai</groupId>
  <artifactId>spring-ai-starter-model-chat-memory-repository-cosmos-db</artifactId>
</dependency>
```

手动构建：

```java
ChatMemoryRepository repository = CosmosDBChatMemoryRepository
    .create(CosmosDBChatMemoryRepositoryConfig.builder()
        .withCosmosClient(cosmosAsyncClient)
        .withDatabaseName("chat-memory-db")
        .withContainerName("conversations")
        .build());
```

配置项：

- `spring.ai.chat.memory.repository.cosmosdb.endpoint`
- `spring.ai.chat.memory.repository.cosmosdb.key`
- `spring.ai.chat.memory.repository.cosmosdb.connection-mode`（默认 `gateway`）
- `spring.ai.chat.memory.repository.cosmosdb.database-name`（默认 `SpringAIChatMemory`）
- `spring.ai.chat.memory.repository.cosmosdb.container-name`（默认 `ChatMemory`）
- `spring.ai.chat.memory.repository.cosmosdb.partition-key-path`（默认 `/conversationId`）

### 4.6 MongoDB Repository

- 实现：`MongoChatMemoryRepository`
- 文档模型灵活，适合快速迭代场景。

依赖：

```xml
<dependency>
  <groupId>org.springframework.ai</groupId>
  <artifactId>spring-ai-starter-model-chat-memory-repository-mongodb</artifactId>
</dependency>
```

手动构建：

```java
ChatMemoryRepository repository = MongoChatMemoryRepository.builder()
    .mongoTemplate(mongoTemplate)
    .build();
```

配置项：

- `spring.ai.chat.memory.repository.mongo.create-indices`（默认 `false`）
- `spring.ai.chat.memory.repository.mongo.ttl`（秒，默认 `0` 表示不自动过期）

## 5. 在 ChatClient 中使用 Memory

Spring AI 提供了内置 Advisor 来接入内存。

### 5.1 MessageChatMemoryAdvisor

- 将历史以“消息集合”形式并入 prompt。

```java
ChatMemory chatMemory = MessageWindowChatMemory.builder().build();

ChatClient chatClient = ChatClient.builder(chatModel)
    .defaultAdvisors(MessageChatMemoryAdvisor.builder(chatMemory).build())
    .build();

String conversationId = "007";
String answer = chatClient.prompt()
    .user("Do I have license to code?")
    .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, conversationId))
    .call()
    .content();
```

### 5.2 PromptChatMemoryAdvisor

- 将历史作为纯文本拼接到系统提示词。
- 可通过 `.promptTemplate()` 自定义模板。
- 模板必须包含占位符：
  - `instructions`（原系统提示）
  - `memory`（检索到的记忆）

### 5.3 VectorStoreChatMemoryAdvisor

- 使用 `VectorStore` 做长时记忆检索，并附加到系统消息。
- 支持 `.promptTemplate()` 自定义。
- 模板必须包含占位符：
  - `instructions`
  - `long_term_memory`

### 5.4 常用 Advisor 参数

- `ChatMemory.CONVERSATION_ID`：会话 ID；默认 `default`。
- `ChatMemory.CHAT_MEMORY_RETRIEVE_SIZE`：历史检索条数；默认 `100`。

> 官方当前限制：工具调用（tool calls）过程中的中间消息默认不会写入 Chat Memory。

## 6. 在 ChatModel 中使用 Memory

直接使用 `ChatModel` 时，需要显式管理读写流程：

```java
ChatMemory chatMemory = MessageWindowChatMemory.builder().build();
String conversationId = "007";

// 第一轮
UserMessage userMessage1 = new UserMessage("My name is James Bond");
chatMemory.add(conversationId, userMessage1);
ChatResponse response1 = chatModel.call(new Prompt(chatMemory.get(conversationId)));
chatMemory.add(conversationId, response1.getResult().getOutput());

// 第二轮
UserMessage userMessage2 = new UserMessage("What is my name?");
chatMemory.add(conversationId, userMessage2);
ChatResponse response2 = chatModel.call(new Prompt(chatMemory.get(conversationId)));
chatMemory.add(conversationId, response2.getResult().getOutput());
```

关键点：

- 调用前先 `add(user)`。
- 调用后把模型输出 `add(assistant)`。
- 下一轮用 `chatMemory.get(conversationId)` 作为 prompt 输入。

## 7. 配置属性总览

### 7.1 JDBC

- `spring.ai.chat.memory.repository.jdbc.initialize-schema`
- `spring.ai.chat.memory.repository.jdbc.schema`
- `spring.ai.chat.memory.repository.jdbc.platform`

### 7.2 Cassandra

- `spring.cassandra.contact-points`
- `spring.cassandra.port`
- `spring.cassandra.local-datacenter`
- `spring.ai.chat.memory.cassandra.time-to-live`
- `spring.ai.chat.memory.cassandra.keyspace`
- `spring.ai.chat.memory.cassandra.messages-column`
- `spring.ai.chat.memory.cassandra.table`
- `spring.ai.chat.memory.cassandra.initialize-schema`

### 7.3 Neo4j

- `spring.ai.chat.memory.repository.neo4j.sessionLabel`
- `spring.ai.chat.memory.repository.neo4j.messageLabel`
- `spring.ai.chat.memory.repository.neo4j.toolCallLabel`
- `spring.ai.chat.memory.repository.neo4j.metadataLabel`
- `spring.ai.chat.memory.repository.neo4j.toolResponseLabel`
- `spring.ai.chat.memory.repository.neo4j.mediaLabel`

### 7.4 Cosmos DB

- `spring.ai.chat.memory.repository.cosmosdb.endpoint`
- `spring.ai.chat.memory.repository.cosmosdb.key`
- `spring.ai.chat.memory.repository.cosmosdb.connection-mode`
- `spring.ai.chat.memory.repository.cosmosdb.database-name`
- `spring.ai.chat.memory.repository.cosmosdb.container-name`
- `spring.ai.chat.memory.repository.cosmosdb.partition-key-path`

### 7.5 MongoDB

- `spring.ai.chat.memory.repository.mongo.create-indices`
- `spring.ai.chat.memory.repository.mongo.ttl`

## 8. 最佳实践与注意事项

1. **区分“记忆”和“历史”**：`ChatMemory` 管上下文，不等于完整审计日志。
2. **conversationId 必须稳定**：建议使用业务会话主键，避免串话。
3. **窗口大小按成本调优**：`maxMessages` 越大，token 成本越高。
4. **生产优先持久化仓库**：测试可用 InMemory，生产建议 JDBC/Cassandra/Neo4j/CosmosDB/MongoDB。
5. **设置 TTL 或归档策略**：避免无限增长，满足合规要求。
6. **对齐 Schema 管理策略**：若使用 Flyway/Liquibase，关闭自动建表（如 JDBC `initialize-schema=never`）。
7. **关注工具调用消息缺口**：涉及工具链审计时，补充自定义记录机制。
8. **模板占位符必须正确**：`PromptChatMemoryAdvisor` 与 `VectorStoreChatMemoryAdvisor` 的占位符不同，配置错误会导致记忆未注入。

## 9. 选型建议（简版）

- **本地开发/PoC**：InMemory。
- **传统企业系统**：JDBC（与现有关系型数据库集成成本低）。
- **高吞吐+TTL治理**：Cassandra。
- **关系推理增强**：Neo4j。
- **Azure 云原生**：Cosmos DB。
- **文档模型灵活扩展**：MongoDB。

---

如需进一步扩展，可在此指南基础上补充：

- 多租户隔离（conversationId 命名规范）
- 记忆压缩策略（摘要化而非纯截断）
- 监控指标（命中率、窗口大小、token 成本）
