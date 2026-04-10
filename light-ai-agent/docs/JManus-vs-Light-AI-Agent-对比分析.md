# JManus vs Light-AI-Agent 架构对比分析

## 目录

1. [整体架构对比](#1-整体架构对比)
2. [Agent 执行流程对比](#2-agent-执行流程对比)
3. [工具管理对比](#3-工具管理对比)
4. [LLM 调用对比](#4-llm-调用对比)
5. [记忆管理对比](#5-记忆管理对比)
6. [执行器对比](#6-执行器对比)
7. [核心类对比表](#7-核心类对比表)
8. [完整调用链对比](#8-完整调用链对比)
9. [功能差异总结](#9-功能差异总结)

---

## 1. 整体架构对比

### 1.1 JManus 架构图

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                              JManus 架构                                     │
├─────────────────────────────────────────────────────────────────────────────┤
│                                                                             │
│  ┌─────────────────────────────────────────────────────────────────────┐   │
│  │                      PlanningCoordinator                             │   │
│  │                    (计划执行协调器)                                   │   │
│  └──────────────────────────────┬──────────────────────────────────────┘   │
│                                 │                                          │
│  ┌──────────────────────────────▼──────────────────────────────────────┐   │
│  │                      PlanExecutorFactory                            │   │
│  │                    (执行器工厂)                                      │   │
│  └──────────────────────────────┬──────────────────────────────────────┘   │
│                                 │                                          │
│  ┌──────────────────────────────▼──────────────────────────────────────┐   │
│  │                         BaseAgent                                   │   │
│  │                           ↓                                         │   │
│  │                       ReActAgent                                    │   │
│  │                           ↓                                         │   │
│  │                       DynamicAgent                                  │   │
│  │                    (Agent 核心)                                      │   │
│  └──────────┬───────────────────┬───────────────────┬──────────────────┘   │
│             │                   │                   │                      │
│  ┌──────────▼────────┐ ┌────────▼────────┐ ┌───────▼────────┐              │
│  │    LlmService     │ │ PlanningFactory │ │ ConversationMem │              │
│  │   (LLM 服务)      │ │  (工具工厂)      │ │  (记忆管理)     │              │
│  │                   │ │                 │ │                 │              │
│  │ • ChatClient缓存  │ │ • 70+内置工具   │ │ • Token限制     │              │
│  │ • 模型管理        │ │ • MCP工具集成   │ │ • 自动压缩      │              │
│  │ • 流式处理        │ │ • 工具转换      │ │ • LLM摘要       │              │
│  └───────────────────┘ └─────────────────┘ └─────────────────┘              │
│                                                                             │
│  ┌─────────────────────────────────────────────────────────────────────┐   │
│  │                    StreamingResponseHandler                         │   │
│  │                      (流式响应处理器)                                │   │
│  └─────────────────────────────────────────────────────────────────────┘   │
│                                                                             │
│  依赖: Spring AI ChatClient, Spring AI ToolCallback                        │
│                                                                             │
└─────────────────────────────────────────────────────────────────────────────┘
```

### 1.2 Light-AI-Agent 架构图

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                          Light-AI-Agent 架构                                 │
├─────────────────────────────────────────────────────────────────────────────┤
│                                                                             │
│  ┌─────────────────────────────────────────────────────────────────────┐   │
│  │                        AgentExecutor                                │   │
│  │                      (Agent 执行器)                                  │   │
│  └──────────────────────────────┬──────────────────────────────────────┘   │
│                                 │                                          │
│  ┌──────────────────────────────▼──────────────────────────────────────┐   │
│  │                          Agent (接口)                               │   │
│  │                           ↓                                         │   │
│  │                        BaseAgent                                    │   │
│  │                           ↓                                         │   │
│  │                        ReActAgent                                   │   │
│  │                      (Agent 核心)                                    │   │
│  └──────────┬───────────────────┬───────────────────┬──────────────────┘   │
│             │                   │                   │                      │
│  ┌──────────▼────────┐ ┌────────▼────────┐ ┌───────▼────────┐              │
│  │   LightAIClient   │ │   ToolRegistry  │ │  AgentMemory   │              │
│  │  (LLM 客户端)     │ │  (工具注册中心)  │ │  (记忆接口)    │              │
│  │                   │ │                 │ │                 │              │
│  │ • 统一API         │ │ • 工具注册      │ │ • 消息管理      │              │
│  │ • 多Provider      │ │ • 工具查询      │ │ • 简单压缩      │              │
│  │ • 中间件链        │ │ • 分组管理      │ │ • Token估算     │              │
│  └───────────────────┘ └─────────────────┘ └─────────────────┘              │
│                                                                             │
│  依赖: light-ai-core (LightAIClient), Spring AI ToolCallback               │
│                                                                             │
└─────────────────────────────────────────────────────────────────────────────┘
```

### 1.3 架构差异总结

| 维度 | JManus | Light-AI-Agent |
|------|--------|----------------|
| **复杂度** | 高（企业级） | 中（轻量级） |
| **模块数** | 10+ 模块 | 6 个模块 |
| **内置工具** | 70+ | 5 |
| **MCP支持** | 完整集成 | 待实现 |
| **流式处理** | 专门的 Handler | 简单实现 |
| **记忆管理** | LLM摘要压缩 | 简单截断 |
| **执行器** | 多种策略 | 单一执行器 |

---

## 2. Agent 执行流程对比

### 2.1 JManus 执行流程

**类继承关系:**
```
BaseAgent (抽象类)
    │
    └── ReActAgent (抽象类，定义 think/act 模式)
            │
            └── DynamicAgent (具体实现)
```

**执行流程:**

```
用户请求
    │
    ▼
BaseAgent.run()
    │
    ├── currentStep = 0
    ├── results = new ArrayList()
    │
    └── runStepRecursive(1, results)           // 递归执行
            │
            ├── 检查 maxSteps 限制
            │
            ├── step() → ReActAgent.step()
            │       │
            │       ├── think() → DynamicAgent.think()
            │       │       │
            │       │       ├── executeWithRetry(3)    // 3次重试
            │       │       │       │
            │       │       │       ├── buildMessages()
            │       │       │       ├── chatClient.prompt().messages().tools().stream()
            │       │       │       ├── streamingResponseHandler.processStreamingResponse()
            │       │       │       │
            │       │       │       └── 返回 StreamingResult
            │       │       │
            │       │       └── 解析响应，决定是否需要工具调用
            │       │
            │       └── act() → DynamicAgent.act()
            │               │
            │               ├── processTools(toolCalls)
            │               │       │
            │               │       ├── 并行/串行执行工具
            │               │       └── ToolCallingManager 执行
            │               │
            │               └── 返回 AgentExecResult
            │
            ├── 根据 AgentState 决定是否继续
            │       ├── IN_PROGRESS → 继续递归
            │       ├── COMPLETED → 返回结果
            │       ├── INTERRUPTED → 停止
            │       └── FAILED → 异常处理
            │
            └── planExecutionRecorder.recordCompleteAgentExecution()
```

**关键代码位置:**

| 方法 | 文件 | 行号 |
|------|------|------|
| `BaseAgent.run()` | `BaseAgent.java` | 292-310 |
| `runStepRecursive()` | `BaseAgent.java` | 318-369 |
| `ReActAgent.step()` | `ReActAgent.java` | 81-97 |
| `DynamicAgent.think()` | `DynamicAgent.java` | 267-296 |
| `DynamicAgent.act()` | `DynamicAgent.java` | 783-823 |
| `executeWithRetry()` | `DynamicAgent.java` | 298-503 |

### 2.2 Light-AI-Agent 执行流程

**类继承关系:**
```
Agent (接口)
    │
    └── BaseAgent (抽象类)
            │
            └── ReActAgent (具体实现)
```

**执行流程:**

```
用户请求
    │
    ▼
Agent.run(input)
    │
    └── BaseAgent.run(input)
            │
            ├── initContext(input)              // 初始化上下文
            │       │
            │       └── AgentContext.builder()
            │               .agentId(id)
            │               .sessionId(UUID)
            │               .maxSteps(properties.getMaxSteps())
            │               .build()
            │
            ├── memory.addUserMessage(input)    // 添加用户消息
            │
            ├── initSystemPrompt()              // 设置系统提示词
            │       │
            │       └── memory.addSystemMessage(buildSystemPrompt())
            │
            └── executeLoop(context)            // 主循环
                    │
                    ├── while(shouldContinue(context))
                    │       │
                    │       ├── think(context)
                    │       │       │
                    │       │       ├── buildReqMessages()
                    │       │       ├── ChatRequest.builder()
                    │       │       │       .toolCallbacks(buildToolCallbacks())
                    │       │       │       .build()
                    │       │       ├── aiClient.chat(request)
                    │       │       └── parseThought(response)
                    │       │
                    │       ├── 判断是否完成 (finished)
                    │       │       └── 返回 AgentResult.success()
                    │       │
                    │       ├── 判断是否需要工具 (needToolCall)
                    │       │       │
                    │       │       └── act(toolCallInfo, context)
                    │       │               │
                    │       │               ├── toolRegistry.getTool(name)
                    │       │               ├── parseToolInput(arguments)
                    │       │               └── tool.execute(input, context)
                    │       │
                    │       └── 记录步骤到 context
                    │
                    └── return AgentResult
```

**关键代码位置:**

| 方法 | 文件 |
|------|------|
| `Agent.run()` | `core/Agent.java:34` |
| `BaseAgent.run()` | `core/BaseAgent.java:68-104` |
| `BaseAgent.executeLoop()` | `core/BaseAgent.java:130` (抽象) |
| `ReActAgent.executeLoop()` | `core/ReActAgent.java:103-216` |
| `ReActAgent.think()` | `core/ReActAgent.java:275-304` |
| `ReActAgent.act()` | `core/ReActAgent.java:310-346` |

### 2.3 执行流程对比表

| 特性 | JManus | Light-AI-Agent |
|------|--------|----------------|
| **执行方式** | 递归 `runStepRecursive()` | 循环 `while(shouldContinue)` |
| **重试机制** | `executeWithRetry(3)` 指数退避 | 无 |
| **状态管理** | `AgentState` 枚举 | `AgentState` 枚举 |
| **步骤记录** | `PlanExecutionRecorder` | `AgentContext.steps` |
| **中断检查** | 每步检查 `isInterrupted` | `stopped.get()` |
| **超时控制** | 无内置 | `AgentExecutor.executeWithTimeout()` |

---

## 3. 工具管理对比

### 3.1 JManus 工具管理

**核心类:** `PlanningFactory`

**工具注册流程:**

```
PlanningFactory.toolCallbackMap(planId, rootPlanId, expectedReturnInfo)
    │
    ├── 1. 创建工具定义列表
    │       │
    │       ├── 内置工具 (70+)
    │       │       ├── BashTool
    │       │       ├── ReadFileOperator
    │       │       ├── WriteFileOperator
    │       │       ├── NavigateBrowserTool
    │       │       ├── ExecuteReadSqlTool
    │       │       └── ...
    │       │
    │       └── MCP 工具
    │               │
    │               ├── mcpService.getFunctionCallbacks(planId)
    │               └── McpTool 适配器包装
    │
    ├── 2. 转换为 Spring AI ToolCallback
    │       │
    │       └── FunctionToolCallback.builder(qualifiedKey, toolDefinition)
    │               .description(...)
    │               .inputSchema(...)
    │               .inputType(...)
    │               .toolMetadata(...)
    │               .build()
    │
    └── 3. 返回 Map<String, ToolCallBackContext>
```

**工具接口设计:**

```java
// ToolCallBiFunctionDef.java
public interface ToolCallBiFunctionDef<I> extends BiFunction<I, ToolContext, ToolExecuteResult> {
    String getServiceGroup();           // 服务组
    String getName();                   // 工具名
    String getDescription();            // 描述
    String getDescriptionWithServiceGroup();
    String getParameters();             // JSON Schema
    Class<I> getInputType();            // 输入类型
    boolean isReturnDirect();           // 是否直接返回
    boolean isSelectable();             // 是否可选择
    void setCurrentPlanId(String planId);
    void setRootPlanId(String rootPlanId);
    void cleanup(String planId);        // 资源清理
    ToolStateInfo getCurrentToolStateStringWithErrorHandler();
}
```

**工具上下文:**

```java
// ToolCallBackContext - 包装工具和回调
public static class ToolCallBackContext {
    private final ToolCallback toolCallback;           // Spring AI 回调
    private final ToolCallBiFunctionDef<?> functionInstance;  // 工具实例
}
```

### 3.2 Light-AI-Agent 工具管理

**核心类:** `ToolRegistry`

**工具注册流程:**

```
ToolRegistry.register(tool)
    │
    ├── tools.put(name, tool)
    │
    └── toolGroups.computeIfAbsent(group, k -> new Set()).add(name)
```

**工具接口设计:**

```java
// ToolDefinition.java
public interface ToolDefinition {
    String getName();                  // 工具名
    String getDescription();           // 描述
    String getParametersSchema();      // JSON Schema
    ToolExecuteResult execute(Object input, ToolContext context);  // 执行
    Class<?> getInputType();           // 输入类型
    
    default String getGroup() { return "default"; }
    default boolean isReturnDirect() { return false; }
    default boolean isSelectable() { return true; }
    default void cleanup(String sessionId) {}
}
```

**工具转换为 ToolCallback:**

```java
// ReActAgent.createToolCallback()
private ToolCallback createToolCallback(ToolDefinition tool) {
    return new ToolCallback() {
        private final ToolDefinition definition = ...;
        
        @Override
        public String call(String toolInput) {
            Object input = parseToolInput(tool, toolInput);
            ToolExecuteResult result = tool.execute(input, null);
            return serializeResult(result.getData());
        }
        
        @Override
        public ToolDefinition getToolDefinition() {
            return definition;
        }
    };
}
```

### 3.3 工具管理对比表

| 特性 | JManus | Light-AI-Agent |
|------|--------|----------------|
| **核心类** | `PlanningFactory` | `ToolRegistry` |
| **工具接口** | `ToolCallBiFunctionDef` | `ToolDefinition` |
| **工具基类** | `AbstractBaseTool` | `AbstractBaseTool` |
| **工具上下文** | `ToolCallBackContext` | 无 |
| **工具分组** | `serviceGroup` | `group` |
| **内置工具数** | 70+ | 5 |
| **MCP集成** | `McpTool` 适配器 | 待实现 |
| **资源清理** | `cleanup(planId)` | `cleanup(sessionId)` |
| **工具状态** | `ToolStateInfo` | 无 |

### 3.4 内置工具对比

| 类别 | JManus | Light-AI-Agent |
|------|--------|----------------|
| **文件操作** | ReadFileOperator, WriteFileOperator, DeleteFileOperator... | ReadFileTool, WriteFileTool, ListDirectoryTool |
| **命令执行** | BashTool | BashExecuteTool |
| **浏览器** | NavigateBrowserTool, ClickBrowserTool, ScreenshotBrowserTool... | 无 |
| **数据库** | ExecuteReadSqlTool, DatabaseWriteTool | 无 |
| **代码执行** | PythonExecute | 无 |
| **搜索** | WebSearchTool | 无 |
| **系统** | ThinkTool, SystemErrorReportTool | SystemErrorReportTool |

---

## 4. LLM 调用对比

### 4.1 JManus LLM 调用

**核心类:** `LlmService` + `StreamingResponseHandler`

**调用流程:**

```
DynamicAgent.executeWithRetry()
    │
    ├── chatClient = llmService.getDynamicAgentChatClient(modelName)
    │       │
    │       └── chatClientCache.computeIfAbsent(modelName, k -> 
    │               ChatClient.builder(openAiChatModel).build())
    │
    ├── 构建消息
    │       │
    │       ├── historyMem (历史记忆)
    │       ├── systemMessage = getThinkMessage()
    │       └── userMessage = currentStepEnvMessage()
    │
    ├── 调用 LLM
    │       │
    │       └── chatClient.prompt()
    │               .messages(messages)
    │               .tools(toolCallbacks)
    │               .options(chatOptions)
    │               .stream().chatResponse()
    │
    └── 处理响应
            │
            └── streamingResponseHandler.processStreamingResponse(
                    responseFlux, contextName, planId, debugMode, 
                    enableEarlyTermination, inputTokenCount)
                    │
                    ├── 合并文本内容
                    ├── 提取工具调用
                    ├── 统计 Token 使用
                    ├── 定期进度日志 (每10秒)
                    │
                    └── 返回 StreamingResult
```

**关键代码位置:**

| 方法 | 文件 |
|------|------|
| `getDynamicAgentChatClient()` | `LlmService.java:92-117` |
| `processStreamingResponse()` | `StreamingResponseHandler.java:170-387` |

### 4.2 Light-AI-Agent LLM 调用

**核心类:** `LightAIClient` (来自 light-ai-core)

**调用流程:**

```
ReActAgent.think(context)
    │
    ├── messages = buildReqMessages()
    │       │
    │       └── memory.getMessages().stream()
    │               .map(this::convertToReqMessage)
    │               .collect(toList())
    │
    ├── 构建 ChatRequest
    │       │
    │       └── ChatRequest.builder()
    │               .providerId(providerId)
    │               .model(properties.getDefaultModel())
    │               .messages(messages)
    │               .temperature(properties.getDefaultTemperature())
    │               .toolCallbacks(buildToolCallbacks())
    │               .build()
    │
    ├── 调用 LLM
    │       │
    │       └── aiClient.chat(request)
    │               │
    │               └── Mono<ChatMessage> → block()
    │
    └── 解析响应
            │
            └── parseThought(response, context)
                    │
                    ├── 提取 content
                    ├── 提取 toolCalls
                    │
                    └── 返回 AgentThought
```

### 4.3 LLM 调用对比表

| 特性 | JManus | Light-AI-Agent |
|------|--------|----------------|
| **LLM 客户端** | `ChatClient` (Spring AI) | `LightAIClient` (自定义) |
| **客户端缓存** | `ConcurrentHashMap` 缓存 | 无 |
| **流式处理** | `StreamingResponseHandler` | 简单 `Flux` 处理 |
| **重试机制** | 3次指数退避重试 | 无 |
| **Token统计** | 详细统计 input/output | 基础统计 |
| **进度日志** | 每10秒输出 | 无 |
| **早停机制** | 支持 | 无 |

---

## 5. 记忆管理对比

### 5.1 JManus 记忆管理

**核心类:** `ConversationMemoryLimitService`

**管理流程:**

```
checkAndCompressIfNeeded(chatMemory, conversationId, maxTokens)
    │
    ├── 计算 Token 数
    │       │
    │       └── tokenizer.estimateTokenCount()
    │
    ├── 判断是否超过阈值 (70%)
    │       │
    │       └── currentTokens > maxTokens * COMPRESSION_THRESHOLD
    │
    └── 压缩记忆
            │
            └── forceCompressConversationMemory()
                    │
                    ├── 1. 分组为对话轮次 (DialogRound)
                    │
                    ├── 2. 确定保留和压缩的轮次
                    │       │
                    │       ├── 保留最新轮次
                    │       └── 压缩旧轮次 (30% 保留)
                    │
                    ├── 3. 使用 LLM 生成摘要
                    │       │
                    │       └── summarizeRounds(roundsToSummarize)
                    │               │
                    │               └── 返回 <state_snapshot> XML 格式
                    │
                    └── 4. 重建记忆
                            │
                            ├── 清空原记忆
                            ├── 添加摘要消息
                            ├── 添加确认消息
                            └── 添加保留的轮次
```

**配置参数:**

```java
// ConversationMemoryLimitService.java:48-51
private static final double DEFAULT_RETENTION_RATIO = 0.3;       // 保留 30%
private static final double DEFAULT_COMPRESSION_THRESHOLD = 0.7; // 70% 触发
```

### 5.2 Light-AI-Agent 记忆管理

**核心类:** `InMemoryAgentMemory`

**管理流程:**

```
compress(maxTokens)
    │
    ├── 计算 Token 数
    │       │
    │       └── estimateTokenCount()
    │               │
    │               └── 每字符 * 0.5
    │
    ├── 判断是否需要压缩
    │       │
    │       └── currentTokens <= maxTokens → 直接返回
    │
    └── 简单截断压缩
            │
            ├── 保留所有系统消息
            │
            ├── 保留最近 30% 的用户/助手消息
            │
            └── 清空原消息，添加压缩后的消息
```

### 5.3 记忆管理对比表

| 特性 | JManus | Light-AI-Agent |
|------|--------|----------------|
| **核心类** | `ConversationMemoryLimitService` | `InMemoryAgentMemory` |
| **存储后端** | `ChatMemory` (Spring AI) | 内存 List |
| **Token估算** | `Tokenizer` 精确计算 | 字符数 * 0.5 估算 |
| **压缩策略** | LLM 摘要压缩 | 简单截断 |
| **压缩触发** | 70% 阈值 | 用户调用 |
| **保留比例** | 30% + 摘要 | 30% |
| **摘要格式** | `<state_snapshot>` XML | 无 |

---

## 6. 执行器对比

### 6.1 JManus 执行器

**核心类:** `PlanningCoordinator` + `PlanExecutor`

**执行流程:**

```
PlanningCoordinator.executeByPlan()
    │
    ├── 1. 创建执行上下文
    │       │
    │       └── ExecutionContext
    │               .currentPlanId
    │               .rootPlanId
    │               .conversationId
    │               .planDepth
    │
    ├── 2. 创建执行器
    │       │
    │       └── planExecutorFactory.createExecutor(plan)
    │               │
    │               ├── DynamicToolPlanExecutor (动态执行)
    │               └── StaticPlanExecutor (静态执行)
    │
    ├── 3. 执行计划
    │       │
    │       └── executor.executeAllStepsAsync(context)
    │               │
    │               └── AbstractPlanExecutor.executeStep()
    │                       │
    │                       ├── getExecutorForStep() → 获取 Agent
    │                       ├── agent.run()
    │                       └── recorder.recordStepEnd()
    │
    └── 4. 后处理
            │
            └── planFinalizer.handlePostExecution()
```

### 6.2 Light-AI-Agent 执行器

**核心类:** `AgentExecutor`

**执行流程:**

```
AgentExecutor.execute(agent, input)
    │
    ├── agent.run(input)
    │       │
    │       └── ReActAgent 内部逻辑
    │
    └── 返回 AgentResult
```

**支持的方法:**

| 方法 | 说明 |
|------|------|
| `execute(agent, input)` | 同步执行 |
| `executeAsync(agent, input)` | 异步执行 |
| `executeWithTimeout(agent, input, timeout)` | 带超时执行 |
| `executeStream(agent, input)` | 流式执行 |
| `executeMultiple(agents, input)` | 并行执行多个 Agent |

### 6.3 执行器对比表

| 特性 | JManus | Light-AI-Agent |
|------|--------|----------------|
| **协调器** | `PlanningCoordinator` | 无 |
| **执行器工厂** | `PlanExecutorFactory` | 无 |
| **执行器** | 多种策略 | `AgentExecutor` |
| **执行上下文** | `ExecutionContext` | `AgentContext` |
| **步骤执行器** | `AbstractPlanExecutor` | `StepExecutor` |
| **后处理器** | `PlanFinalizer` | 无 |
| **异步执行** | `CompletableFuture` | `CompletableFuture` |
| **超时控制** | 无 | `executeWithTimeout()` |
| **多Agent执行** | 无 | `executeMultiple()` |

---

## 7. 核心类对比表

### 7.1 Agent 相关

| 功能 | JManus | Light-AI-Agent |
|------|--------|----------------|
| Agent 接口 | 无 | `Agent.java` |
| Agent 基类 | `BaseAgent.java` | `BaseAgent.java` |
| ReAct 实现 | `ReActAgent.java` | `ReActAgent.java` |
| 动态 Agent | `DynamicAgent.java` | 无 |
| Agent 状态 | `AgentState.java` | `AgentState.java` |
| Agent 结果 | `AgentExecResult.java` | `AgentResult.java` |

### 7.2 工具相关

| 功能 | JManus | Light-AI-Agent |
|------|--------|----------------|
| 工具接口 | `ToolCallBiFunctionDef.java` | `ToolDefinition.java` |
| 工具基类 | `AbstractBaseTool.java` | `AbstractBaseTool.java` |
| 工具注册 | `PlanningFactory.java` | `ToolRegistry.java` |
| 工具上下文 | `ToolContext.java` | `ToolContext.java` |
| 执行结果 | `ToolExecuteResult.java` | `ToolExecuteResult.java` |

### 7.3 LLM 相关

| 功能 | JManus | Light-AI-Agent |
|------|--------|----------------|
| LLM 服务 | `LlmService.java` | `LightAIClient.java` |
| 流式处理 | `StreamingResponseHandler.java` | 简单 Flux |
| Token 统计 | `TokenCountService.java` | 基础实现 |

### 7.4 记忆相关

| 功能 | JManus | Light-AI-Agent |
|------|--------|----------------|
| 记忆接口 | `ChatMemory` (Spring AI) | `AgentMemory.java` |
| 记忆限制 | `ConversationMemoryLimitService.java` | 无独立类 |
| 内存实现 | Spring AI 内置 | `InMemoryAgentMemory.java` |

### 7.5 执行相关

| 功能 | JManus | Light-AI-Agent |
|------|--------|----------------|
| 协调器 | `PlanningCoordinator.java` | 无 |
| 执行器工厂 | `PlanExecutorFactory.java` | 无 |
| 执行器 | `AbstractPlanExecutor.java` | `AgentExecutor.java` |
| 步骤执行 | `executeStep()` | `StepExecutor.java` |
| 后处理器 | `PlanFinalizer.java` | 无 |

---

## 8. 完整调用链对比

### 8.1 JManus 完整调用链

```
用户请求: "帮我分析项目结构"
    │
    ▼
PlanningCoordinator.executeByPlan()
    │
    ├── ExecutionContext context = new ExecutionContext()
    │
    ├── PlanExecutor executor = planExecutorFactory.createExecutor(plan)
    │
    └── executor.executeAllStepsAsync(context)
            │
            └── AbstractPlanExecutor.executeStep(step, context)
                    │
                    ├── BaseAgent executor = getExecutorForStep(context, step)
                    │       │
                    │       └── new DynamicAgent(llmService, planningFactory, ...)
                    │
                    └── executor.run()
                            │
                            └── BaseAgent.run()
                                    │
                                    └── runStepRecursive(1, results)
                                            │
                                            ├── step() → ReActAgent.step()
                                            │       │
                                            │       ├── think()
                                            │       │       │
                                            │       │       ├── executeWithRetry(3)
                                            │       │       │       │
                                            │       │       │       ├── ChatClient client = llmService.getChatClient()
                                            │       │       │       │
                                            │       │       │       ├── List<Message> messages = buildMessages()
                                            │       │       │       │       ├── historyMem
                                            │       │       │       │       ├── systemMessage
                                            │       │       │       │       └── userMessage
                                            │       │       │       │
                                            │       │       │       ├── Flux<ChatResponse> response = client.prompt()
                                            │       │       │       │       .messages(messages)
                                            │       │       │       │       .tools(toolCallbacks)
                                            │       │       │       │       .stream()
                                            │       │       │       │
                                            │       │       │       ├── StreamingResult result = streamingResponseHandler
                                            │       │       │       │       .processStreamingResponse(response)
                                            │       │       │       │
                                            │       │       │       └── return result
                                            │       │       │
                                            │       │       └── 解析响应，返回是否需要工具调用
                                            │       │
                                            │       └── act() (如果需要工具)
                                            │               │
                                            │               ├── processTools(toolCalls)
                                            │               │       │
                                            │               │       └── ToolCallingManager.execute()
                                            │               │               │
                                            │               │               └── tool.execute()
                                            │               │
                                            │               └── return AgentExecResult
                                            │
                                            └── 根据 AgentState 决定继续或返回
```

### 8.2 Light-AI-Agent 完整调用链

```
用户请求: "帮我分析项目结构"
    │
    ▼
AgentController.run(input)
    │
    └── agentService.execute("WebAgent", input)
            │
            └── AgentExecutor.execute(agent, input)
                    │
                    └── agent.run(input)
                            │
                            └── BaseAgent.run(input)
                                    │
                                    ├── AgentContext context = initContext(input)
                                    │
                                    ├── memory.addUserMessage(input)
                                    │
                                    ├── initSystemPrompt()
                                    │
                                    └── executeLoop(context)  // ReActAgent
                                            │
                                            ├── while(shouldContinue(context))
                                            │       │
                                            │       ├── think(context)
                                            │       │       │
                                            │       │       ├── List<ReqMessage> messages = buildReqMessages()
                                            │       │       │       │
                                            │       │       │       └── memory.getMessages()
                                            │       │       │
                                            │       │       ├── ChatRequest request = ChatRequest.builder()
                                            │       │       │       .providerId(providerId)
                                            │       │       │       .model(properties.getDefaultModel())
                                            │       │       │       .messages(messages)
                                            │       │       │       .toolCallbacks(buildToolCallbacks())
                                            │       │       │       .build()
                                            │       │       │
                                            │       │       ├── ChatMessage response = aiClient.chat(request).block()
                                            │       │       │
                                            │       │       └── AgentThought thought = parseThought(response)
                                            │       │               │
                                            │       │               ├── 提取 content
                                            │       │               ├── 提取 toolCalls
                                            │       │               │
                                            │       │               └── return AgentThought
                                            │       │
                                            │       ├── if (thought.isFinished())
                                            │       │       └── return AgentResult.success(thought.getFinalAnswer())
                                            │       │
                                            │       └── if (thought.isNeedToolCall())
                                            │               │
                                            │               └── act(toolCallInfo, context)
                                            │                       │
                                            │                       ├── ToolDefinition tool = toolRegistry.getTool(name)
                                            │                       │
                                            │                       ├── Object input = parseToolInput(tool, arguments)
                                            │                       │
                                            │                       ├── ToolContext toolContext = ToolContext.builder()
                                            │                       │       .agentContext(context)
                                            │                       │       .build()
                                            │                       │
                                            │                       └── ToolExecuteResult result = tool.execute(input, toolContext)
                                            │
                                            └── return AgentResult
```

---

## 9. 功能差异总结

### 9.1 JManus 优势

| 功能 | 描述 |
|------|------|
| **企业级架构** | 完整的协调器、执行器、后处理器架构 |
| **丰富工具** | 70+ 内置工具，覆盖文件、浏览器、数据库等 |
| **MCP集成** | 完整的 MCP 工具集成支持 |
| **记忆管理** | LLM 摘要压缩，智能保留关键信息 |
| **流式处理** | 专门的 StreamingResponseHandler |
| **重试机制** | 3次指数退避重试 |
| **进度监控** | 定期日志输出，防止用户感知卡顿 |
| **执行追踪** | PlanExecutionRecorder 记录完整执行过程 |

### 9.2 Light-AI-Agent 优势

| 功能 | 描述 |
|------|------|
| **轻量级** | 模块少，易于理解和集成 |
| **统一LLM接口** | 使用 LightAIClient 统一多 Provider |
| **Builder 模式** | AgentBuilder 流畅 API 创建 Agent |
| **超时控制** | 内置超时执行支持 |
| **多 Agent 执行** | 支持并行执行多个 Agent |
| **简单记忆** | 内存实现，易于扩展 |

### 9.3 建议改进方向

| 方向 | 建议 |
|------|------|
| **工具丰富度** | 添加更多内置工具（浏览器、数据库、搜索等） |
| **MCP集成** | 集成 light-ai-mcp 模块的 MCP 能力 |
| **记忆管理** | 实现 LLM 摘要压缩 |
| **重试机制** | 添加带指数退避的重试 |
| **流式处理** | 完善流式响应处理 |
| **执行追踪** | 添加执行记录和追踪能力 |

---

## 附录: 文件路径索引

### JManus 关键文件

```
H:/tmp/code/JManus/src/main/java/com/alibaba/cloud/ai/lynxe/
├── agent/
│   ├── BaseAgent.java
│   ├── ReActAgent.java
│   ├── DynamicAgent.java
│   └── AgentState.java
├── planning/
│   └── PlanningFactory.java
├── tool/
│   ├── ToolCallBiFunctionDef.java
│   ├── AbstractBaseTool.java
│   └── builtin/
├── llm/
│   ├── LlmService.java
│   ├── StreamingResponseHandler.java
│   └── ConversationMemoryLimitService.java
└── runtime/
    ├── service/PlanningCoordinator.java
    └── executor/
        ├── AbstractPlanExecutor.java
        └── factory/PlanExecutorFactory.java
```

### Light-AI-Agent 关键文件

```
E:/Code/Study/light-ai/light-ai-agent/src/main/java/cn/lightr/ai/agent/
├── core/
│   ├── Agent.java
│   ├── BaseAgent.java
│   ├── ReActAgent.java
│   ├── AgentState.java
│   ├── AgentContext.java
│   └── AgentResult.java
├── tool/
│   ├── ToolDefinition.java
│   ├── ToolRegistry.java
│   ├── AbstractBaseTool.java
│   └── builtin/
├── memory/
│   ├── AgentMemory.java
│   └── InMemoryAgentMemory.java
├── executor/
│   ├── AgentExecutor.java
│   └── StepExecutor.java
├── builder/
│   └── AgentBuilder.java
└── config/
    ├── AgentProperties.java
    └── AgentAutoConfiguration.java
```

---

*文档生成时间: 2026-04-07*
*JManus 版本: Latest*
*Light-AI-Agent 版本: 1.0.0*