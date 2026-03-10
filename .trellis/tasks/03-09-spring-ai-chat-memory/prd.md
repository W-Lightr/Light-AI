# Spring AI Chat Memory Integration

## Goal

Implement AI memory functionality based on Spring AI's Chat Memory feature, creating a new module that manages conversation history with flexible storage backend support (MySQL, PostgreSQL, file, in-memory, etc.) and seamless integration with the existing light-ai framework.

## What I Already Know

### Project Structure
- Maven multi-module project with Java 17
- Existing modules:
  - `light-ai-core`: Core AI client with unified API, multi-provider support
  - `light-ai-mcp`: MCP (Model Context Protocol) integration
  - `light-ai-dependencies`: BOM for dependency management
- Uses Spring Boot 3.5.7 and Spring AI 1.1.2
- Already has Spring AI integration with OpenAI, ZhipuAI, and Anthropic providers
- Uses reactive programming (Reactor) with Mono/Flux

### Current Architecture
- `LightAIClient`: Unified client interface
- `ChatRequest`/`ChatMessage`: Request/response models
- Middleware chain system for extensibility
- Dynamic provider management
- Configuration via YAML or JSON files

### Spring AI Chat Memory Reference
- Official docs: https://docs.spring.io/spring-ai/reference/api/chat-memory.html
- Provides conversation history management
- Supports multiple storage backends

## Assumptions (Temporary)

- New module will be named `light-ai-chat-memory`
- Will follow existing project conventions (package structure, naming, configuration patterns)
- Should integrate with existing `LightAIClient` without breaking changes
- Storage backends should be pluggable via Spring Boot auto-configuration

## Decisions

### Module Structure ✅
**Decision**: Standalone module `light-ai-chat-memory`
- Separate module that users can optionally add as a dependency
- Follows existing pattern (like light-ai-mcp)
- Clean separation, optional feature
- Will be added to `light-ai-dependencies` BOM

### Storage Backends ✅
**Decision**: Implement all four storage backends in first version
1. **In-memory** (default, no external dependencies)
2. **File-based** (JSON storage, simple persistence)
3. **MySQL/PostgreSQL** (JDBC-based, production-ready)
4. **Redis** (high-performance, distributed systems)

Implementation approach:
- Common interface for all storage backends
- Auto-configuration based on available dependencies
- Default to in-memory if no storage configured

### API Design ✅
**Decision**: Automatic via middleware
- Add middleware to `LightAIClient` that automatically tracks conversations
- Users provide `conversationId` in `ChatRequest`
- Seamless integration with existing code
- Middleware automatically:
  - Loads conversation history before request
  - Saves new messages after response
  - Handles both streaming and non-streaming requests

Optional explicit API will also be provided for advanced use cases:
- `ChatMemoryService.getHistory(conversationId)`
- `ChatMemoryService.clearHistory(conversationId)`
- `ChatMemoryService.deleteConversation(conversationId)`

### Conversation Management ✅
**Decision**: User-provided conversationId only
- Users must explicitly provide `conversationId` in `ChatRequest`
- Simple and explicit approach
- Users have full control over conversation grouping
- No automatic UUID generation (avoids unintended fragmentation)
- Clear error message if conversationId is missing when memory is enabled

Example usage:
```java
ChatRequest request = ChatRequest.builder()
    .providerId("openai")
    .conversationId("user123-session456")  // Required when memory enabled
    .messages(List.of(ReqMessage.user("Hello")))
    .build();
```

## Open Questions

## Requirements (Evolving)

### 核心功能
- 集成 Spring AI Chat Memory
- 支持多种存储后端(可配置)
- 提供对话历史管理
- 与现有 `LightAIClient` 集成

### 存储后端
1. **内存存储** (默认,无外部依赖)
2. **文件存储** (JSON格式)
3. **JDBC存储** (MySQL, PostgreSQL)
4. **Redis存储** (高性能场景)

### 配置方式
- 遵循现有配置模式 (YAML/JSON)
- 易于启用/禁用
- 通过配置选择存储后端
- 外部存储的连接设置

### 中间件集成
- 自动加载对话历史
- 自动保存新消息
- 支持流式和非流式请求
- 可配置的优先级

### 显式API (高级用例)
- `getHistory(conversationId)`: 获取历史记录
- `clearHistory(conversationId)`: 清空历史
- `deleteConversation(conversationId)`: 删除对话
- `getConversations()`: 列出所有对话ID

### 历史记录限制 (MVP)
- **最大消息数限制**: 可配置最大保留消息数(默认100条)
- **Token数量限制**: 可配置最大Token数(避免超出模型上下文)
- **策略选择**:
  - 保留最近N条消息
  - 保留系统消息+最近N条用户/助手消息
  - 基于Token数动态调整
- **配置示例**:
  ```yaml
  lightr:
    ai:
      chat-memory:
        max-messages: 100
        max-tokens: 4000
        strategy: keep-recent  # keep-recent | keep-system-and-recent
  ```

### 并发安全和失败降级 (MVP)
- **并发控制** (可选功能，默认关闭):
  - 同一conversationId的并发请求串行化处理
  - 使用分布式锁(Redis)
  - 可配置锁超时时间
  - 需要Redis依赖，默认关闭
  - 配置示例:
    ```yaml
    lightr:
      ai:
        chat-memory:
          concurrency-control:
            enabled: false  # 默认关闭
            lock-timeout: 30s
    ```
- **失败降级策略**:
  - 存储失败时记录日志但不阻断请求
  - 可配置降级模式: `fail-fast` | `fail-silent` | `fallback-memory`
  - `fail-fast`: 存储失败时抛出异常
  - `fail-silent`: 存储失败时仅记录日志,继续处理
  - `fallback-memory`: 存储失败时降级到内存存储
- **数据一致性**:
  - 流式响应完整接收后再保存
  - 支持事务性存储(JDBC)
  - 失败重试机制(可配置)

## Acceptance Criteria

### 模块结构
- [ ] 创建 `light-ai-chat-memory` 模块,符合Maven结构
- [ ] 添加到 `light-ai-dependencies` BOM
- [ ] 遵循现有包命名规范 (`cn.lightr.ai.memory`)

### 核心功能
- [ ] 集成 Spring AI Chat Memory
- [ ] 实现4种存储后端(内存、文件、JDBC、Redis)
- [ ] 中间件自动加载/保存对话历史
- [ ] 支持流式和非流式请求

### 历史记录限制
- [ ] 实现最大消息数限制
- [ ] 实现最大Token数限制
- [ ] 支持多种保留策略(keep-recent, keep-system-and-recent)
- [ ] 可通过YAML配置

### 并发安全 (可选功能，默认关闭)
- [ ] 同一conversationId的请求串行化
- [ ] 支持分布式锁(Redis)
- [ ] 可配置锁超时时间
- [ ] 默认关闭，需要显式启用

### 失败降级
- [ ] 实现三种降级模式(fail-fast, fail-silent, fallback-memory)
- [ ] 存储失败时的日志记录
- [ ] 流式响应的数据一致性保证

### 配置和集成
- [ ] YAML配置支持(遵循现有模式)
- [ ] 与 `LightAIClient` 无缝集成(向后兼容)
- [ ] 显式API提供(getHistory, clearHistory等)

### 文档和测试
- [ ] README文档(使用示例、配置说明)
- [ ] 单元测试(各存储后端)
- [ ] 集成测试(中间件、并发场景)
- [ ] 配置示例文件

## Definition of Done

- Tests added/updated (unit tests for storage backends)
- Lint / typecheck / CI green
- Documentation updated (README with usage examples)
- Integration example provided

## Out of Scope (Explicit)

### 不在此版本实现
- **对话摘要**: 自动压缩长对话(未来版本)
- **多模态支持**: 图片、文件等消息类型的存储
- **存储迁移工具**: 从一种存储迁移到另一种
- **批量操作**: 批量导出/导入对话历史
- **监控指标**: Prometheus/Micrometer集成
- **过期清理**: 自动清理过期对话(TTL)
- **多用户共享**: 对话共享和权限管理
- **搜索分析**: 对话内容搜索和分析功能
- **对话分支**: 支持对话的分支和合并
- **本地锁实现**: 仅实现Redis分布式锁，不实现本地锁(避免复杂度)

## Technical Notes

### Files Inspected
- `pom.xml`: Root project structure
- `light-ai-dependencies/pom.xml`: Spring AI 1.1.2, Spring Boot 3.5.7
- `light-ai-core/README.md`: Existing architecture and patterns
- `README.md`: Project overview

### Constraints
- Must use Spring AI 1.1.2 (already in dependencies)
- Must follow reactive programming patterns (Reactor)
- Must be compatible with Java 17
- Should follow existing configuration patterns

### Spring AI Chat Memory Resources
- Official documentation: https://docs.spring.io/spring-ai/reference/api/chat-memory.html
- Need to research specific implementation details from Spring AI docs
