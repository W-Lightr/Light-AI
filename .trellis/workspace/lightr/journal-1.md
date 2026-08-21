# Journal - lightr (Part 1)

> AI development session journal
> Started: 2026-03-09

---



## Session 1: 实现Spring AI Chat Memory动态上下文限制功能

**Date**: 2026-03-11
**Task**: 实现Spring AI Chat Memory动态上下文限制功能

### Summary

(Add summary)

### Main Changes

## 功能实现

实现了 Spring AI Chat Memory 的动态上下文限制功能，允许前端在每次请求时动态调整上下文消息数量和 Token 数量。

### 核心特性

| 特性 | 描述 |
|------|------|
| 动态参数 | 支持 `contextMaxMessages` 和 `contextMaxTokens` 请求级参数 |
| 配置优先级 | 动态参数 > 配置文件默认值 |
| 双向支持 | 同时支持非流式和流式请求 |
| 向下兼容 | 不传参数时使用配置文件默认值 |

### 实现细节

**1. ChatRequest 扩展** (light-ai-core)
- 添加 `contextMaxMessages` 字段
- 添加 `contextMaxTokens` 字段
- 通过 Builder 模式设置

**2. 参数传递链路**
```
ChatRequest → LightAIClient (extraArgs) → Middleware → ChatMemoryService → HistoryLimiterService
```

**3. 修改的文件**
- `ChatRequest.java` - 添加动态参数字段
- `LightAIClient.java` - 传递参数到 extraArgs
- `ChatMemoryService.java` - 重载 getHistory() 方法
- `HistoryLimiterService.java` - 重载 applyLimits() 方法
- `ChatMemoryMiddleware.java` - 提取并传递动态参数
- `ChatMemoryStreamMiddleware.java` - 流式支持
- `使用文档.md` - 添加使用示例

### 使用示例

```java
// 长对话场景 - 需要更多上下文
ChatRequest request = ChatRequest.builder()
    .providerId("openai")
    .conversationId("user-123")
    .messages(List.of(ReqMessage.user("继续刚才的话题")))
    .contextMaxMessages(200)    // 动态设置
    .contextMaxTokens(8000)
    .build();

// 快速响应场景 - 减少上下文
ChatRequest quickRequest = ChatRequest.builder()
    .providerId("openai")
    .conversationId("user-123")
    .messages(List.of(ReqMessage.user("简单问题")))
    .contextMaxMessages(10)
    .contextMaxTokens(1000)
    .build();
```

### 技术亮点

1. **参数传递设计**: 使用 extraArgs 传递动态参数，避免修改核心接口
2. **方法重载**: 保持向下兼容，不影响现有代码
3. **优先级处理**: `null` 检查实现配置覆盖逻辑
4. **日志追踪**: 添加详细日志记录动态参数使用情况

### 测试建议

1. 测试默认配置（不传动态参数）
2. 测试动态参数覆盖配置
3. 测试流式和非流式请求
4. 验证日志输出正确性


### Git Commits

| Hash | Message |
|------|---------|
| `adf1114` | (see git log) |

### Testing

- [OK] (Add test results)

### Status

[OK] **Completed**

### Next Steps

- None - task complete


## Session 2: Chat Memory 增强：删除单条消息功能

**Date**: 2026-03-20
**Task**: Chat Memory 增强：删除单条消息功能

### Summary

(Add summary)

### Main Changes

## 完成内容

### 新增功能
| 功能 | 描述 |
|------|------|
| deleteMessage 方法 | 支持删除单条消息（逻辑删除） |
| ChatMemoryHelper 增强 | 新增 deleteMessage/deleteMessageSync 方法 |
| 文档更新 | 更新使用文档，添加删除单条消息说明 |

### 实现细节
- **JdbcChatMemoryStorage**: 使用 `UPDATE SET deleted = 1` 逻辑删除
- **RedisChatMemoryStorage**: MessageDTO 添加 id 字段，支持按 ID 删除
- **FileChatMemoryStorage**: MessageDTO 已有 id 字段，支持按 ID 删除
- **InMemoryChatMemoryStorage**: 使用 removeIf 按 ID 删除
- **ChatMemoryService**: 新增 deleteMessage 方法，支持失败降级
- **ChatMemoryHelper**: 新增异步和同步版本的删除方法

### 更新文件
- `light-ai-chat-memory/src/main/java/cn/lightr/ai/memory/storage/ChatMemoryStorage.java`
- `light-ai-chat-memory/src/main/java/cn/lightr/ai/memory/storage/JdbcChatMemoryStorage.java`
- `light-ai-chat-memory/src/main/java/cn/lightr/ai/memory/storage/RedisChatMemoryStorage.java`
- `light-ai-chat-memory/src/main/java/cn/lightr/ai/memory/storage/FileChatMemoryStorage.java`
- `light-ai-chat-memory/src/main/java/cn/lightr/ai/memory/storage/InMemoryChatMemoryStorage.java`
- `light-ai-chat-memory/src/main/java/cn/lightr/ai/memory/service/ChatMemoryService.java`
- `light-ai-chat-memory/src/main/java/cn/lightr/ai/memory/util/ChatMemoryHelper.java`
- `light-ai-chat-memory/使用文档.md`


### Git Commits

| Hash | Message |
|------|---------|
| `6242994` | (see git log) |

### Testing

- [OK] (Add test results)

### Status

[OK] **Completed**

### Next Steps

- None - task complete


## Session 3: 移除Maven中央仓库发布配置

**Date**: 2026-04-02
**Task**: 移除Maven中央仓库发布配置

### Summary

(Add summary)

### Main Changes

| 文件 | 删除内容 |
|------|----------|
| pom.xml | scm、licenses、developers、maven-source-plugin、maven-javadoc-plugin、maven-gpg-plugin、central-publishing-maven-plugin |
| light-ai-dependencies/pom.xml | url、licenses、developers、scm、maven-source-plugin、maven-javadoc-plugin、maven-gpg-plugin、central-publishing-maven-plugin |

**保留配置**:
- flatten-maven-plugin - 用于统一管理 ${revision} 版本变量


### Git Commits

| Hash | Message |
|------|---------|
| `fc55876` | (see git log) |

### Testing

- [OK] (Add test results)

### Status

[OK] **Completed**

### Next Steps

- None - task complete


## Session 4: light-ai-agent 文件工具实现与循环检测优化

**Date**: 2026-04-10
**Task**: light-ai-agent 文件工具实现与循环检测优化

### Summary

(Add summary)

### Main Changes

## light-ai-agent 文件系统工具与循环检测优化

### 新增功能
| 功能 | 描述 |
|------|------|
| 文件工具 | 实现 ReadFileTool, WriteFileTool, ListDirectoryTool |
| 循环检测 | 增强工具循环检测，追踪工具名称历史 |
| 系统提示 | 优化 Agent 系统提示词，强调任务完成后调用 terminate |

### 修复问题
| 问题 | 解决方案 |
|------|----------|
| JSON 参数解析失败 | 添加 @JsonProperty/@JsonAlias 注解支持 snake_case 和 camelCase |
| 工具重复调用 | 检测同一工具连续调用 3 次自动终止 Agent |
| 任务不终止 | 增强 WriteFileTool 返回提示，引导 LLM 调用 terminate |

### 更新文件
- `light-ai-agent/src/main/java/cn/lightr/ai/agent/tool/builtins/ReadFileTool.java`
- `light-ai-agent/src/main/java/cn/lightr/ai/agent/tool/builtins/WriteFileTool.java`
- `light-ai-agent/src/main/java/cn/lightr/ai/agent/tool/builtins/ListDirectoryTool.java`
- `light-ai-agent/src/main/java/cn/lightr/ai/agent/core/DynamicAgent.java`
- `light-ai-agent/src/main/java/cn/lightr/ai/agent/config/AgentAutoConfiguration.java`


### Git Commits

| Hash | Message |
|------|---------|
| `ccdad62` | (see git log) |

### Testing

- [OK] (Add test results)

### Status

[OK] **Completed**

### Next Steps

- None - task complete


## Session 5: Agent执行记录系统与轮询API实现

**Date**: 2026-04-15
**Task**: Agent执行记录系统与轮询API实现

### Summary

## 主要功能
| 功能 | 描述 |
|------|------|
| 执行记录系统 | 四层记录结构: Plan-Agent-ThinkAct-ToolInfo |
| 轮询API | 替代SSE，更稳定的执行监控 |
| 中文输出 | 系统提示词强制中文响应 |
| 前端增强 | 详细/简洁模式切换 |

## 关键改动
- DynamicAgent: 移除SSE，添加中文提示词
- PlanExecutionRecorder: 接口设计
- InMemoryPlanExecutionRecorder: @ConditionalOnMissingBean
- PollingExecutionController: 轮询API
- polling.html: 模式切换UI

### Main Changes

(Add details)

### Git Commits

| Hash | Message |
|------|---------|
| `587cddc` | (see git log) |

### Testing

- [OK] (Add test results)

### Status

[OK] **Completed**

### Next Steps

- None - task complete


## Session 6: Agent执行记录系统与轮询API实现

**Date**: 2026-04-16
**Task**: Agent执行记录系统与轮询API实现

### Summary

## 主要功能

| 功能 | 描述 |
|------|------|
| 执行记录系统 | 四层记录结构: Plan → Agent → ThinkAct → ToolInfo |
| 轮询API | 替代SSE，更稳定的执行监控方式 |
| 中文输出 | 系统提示词强制中文响应 |
| 前端增强 | 详细/简洁模式切换，完整执行过程展示 |

## 关键改动

| 文件 | 改动 |
|------|------|
| DynamicAgent.java | 移除SSE代码，添加中文提示词，执行记录集成 |
| PlanExecutionRecorder | 接口设计，支持自定义存储实现 |
| InMemoryPlanExecutionRecorder | @ConditionalOnMissingBean自动禁用机制 |
| AgentBuilderFactory | 重构构造器，移除eventPublisher |
| AgentAutoConfiguration | 注册recorder bean |
| PollingExecutionController | 轮询API，返回完整ThinkAct详情 |
| polling.html | 详细/简洁模式切换UI |

## 架构设计

- **依赖模块职责**: 只提供接口和默认内存实现
- **应用方职责**: 提供Controller、自定义存储实现
- **自动禁用**: 用户自定义实现会自动禁用InMemory版本

## 已删除文件

- ExecutionEventPublisher.java
- ExecutionEvent.java
- ExecutionEventType.java
- ExecutionStatusController.java (依赖模块不应有Controller)
- SseExecutionController.java

### Main Changes



### Git Commits

| Hash | Message |
|------|---------|
| `587cddc` | (see git log) |

### Testing

- [OK] (Add test results)

### Status

[OK] **Completed**

### Next Steps

- None - task complete


## Session 7: Agent工具控制机制检查与修复

**Date**: 2026-04-30
**Task**: Agent工具控制机制检查与修复

### Summary

(Add summary)

### Main Changes

## 工作内容

### 问题修复
- 修复 ConfigurableDynaAgent.getToolCallList() 覆盖问题：删除错误传递 null 的 override，继承 DynamicAgent 正确实现

### 举一反三检查
验证所有 Agent 类的 getToolCallList 实现：

| 类 | 实现方式 | 状态 |
|---|---|---|
| BaseAgent | abstract 定义 | ✅ 无问题 |
| ReActAgent | 无 override | ✅ 无问题 |
| DynamicAgent | `getToolCallbacks(availableToolKeys)` | ✅ 正确实现 |
| ConfigurableDynaAgent | 无 override (已删除) | ✅ 已修复 |

### 新增文件
- `ToolRegistry.java` - 工具注册接口
- `ToolMetadata.java` - 工具元数据
- `DefaultToolRegistry.java` - 默认实现 (收集内置+外部+MCP工具)

### 工具控制策略
- `availableToolKeys = null` → 所有工具
- `availableToolKeys = []` → 无工具 (显式控制)
- `availableToolKeys = ["key1", "key2"]` → 仅指定工具


### Git Commits

| Hash | Message |
|------|---------|
| `d34ed5f` | (see git log) |

### Testing

- [OK] (Add test results)

### Status

[OK] **Completed**

### Next Steps

- None - task complete


## Session 8: Bootstrap Guidelines - Fill backend development guidelines

**Date**: 2026-05-06
**Task**: Bootstrap Guidelines - Fill backend development guidelines
**Branch**: `master`

### Summary

Filled all 5 backend guideline files (directory-structure, database, error-handling, logging, quality) with real code examples from the Light-AI codebase. Documented Java 17 + Spring Boot multi-module architecture, in-memory storage patterns, result-object error handling, SLF4J logging, and code quality standards.

### Main Changes

(Add details)

### Git Commits

| Hash | Message |
|------|---------|
| `fafdfc1` | (see git log) |

### Testing

- [OK] (Add test results)

### Status

[OK] **Completed**

### Next Steps

- None - task complete


## Session 9: 修复工具注册重复和过滤问题

**Date**: 2026-05-14
**Task**: 修复工具注册重复和过滤问题
**Branch**: `master`

### Summary

修复 tools() 传入工具实例时 effectiveToolKeys 未设置导致 agent 获取所有工具的问题；在 ToolCallbackProvider.getToolCallbacks 中加入去重逻辑，临时工具优先于 ToolRegistry，解决 Multiple tools with the same name 错误

### Main Changes

(Add details)

### Git Commits

| Hash | Message |
|------|---------|
| `3e582f5` | (see git log) |

### Testing

- [OK] (Add test results)

### Status

[OK] **Completed**

### Next Steps

- None - task complete

## Session 10: 阶段4 API 兼容性 javap 检查（#13）

**Date**: 2026-08-21
**Task**: 阶段4 API 兼容性 javap 检查
**Branch**: `upgrade/spring-ai-2-0`

### Summary

对比本地 m2 中 light-ai 各模块 1.0.2 vs 2.0.0 的 javap -public 签名（5 模块共 164 个 top-level class），确认无破坏性 API 变化，无需额外迁移项。

### Main Changes

无源码改动（纯验证检查）。

（后续 commit 见 git log）

### 检查结果

1. **类集合一致性**：5 模块（core/agent/chat-memory/mcp-client/mcp-server）1.0.2 与 2.0.0 top-level class 集合完全一致（53/56/15/23/17 = 164 个），无类被删除、无新增类。内部类单独核对 ReqMessage$ReqMessageBuilder 亦一致。
2. **签名差异仅 2 处（均已在既有迁移记录内）**：
   - `LightAiAutoConfiguration`：2.0.0 新增 `ObjectMapper objectMapper()` bean（@Bean 回退，解决 Boot 4 / Jackson 2 未自动提供 ObjectMapper 的问题，#9 已处理）。其余方法签名全部不变。
   - `ReqMessage`：2.0.0 新增 `List<ToolCall> getToolCalls()/setToolCalls()` 与 `toolCalls(List<ToolCall>)` builder 方法，并新增 4 参构造器；删除的是旧 3 参构造器 `(MessageRole, String, String)`（内部实现细节，仓库内 3 处调用点均使用 builder，不构成破坏性 API）。
3. **结论**：对外公共 API 兼容，删除/新增均与已记录的迁移项（zhipuai 移除、anthropic builder 化、internalToolExecutionEnabled 手动执行、mcp 2.0 结构变化）对应，无未记录的破坏性变化。

### 验证要点

- javap CRLF 陷阱已修：jar tf / javap 输出行先 `replace(/\r$/, '')` 再过滤，才得到正确计数（此前 CRLF 行尾导致 class 数为 0）。

### Status

[OK] **Completed**

### Next Steps

- 阶段5 收尾（#14）：spec 更新、提交、mvn deploy、task.py archive、push
