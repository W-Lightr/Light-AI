# Light AI Agent

一个基于 ReAct (Reasoning + Acting) 模式的智能 Agent 框架，对标 JManus 设计理念。

## 简介

Light AI Agent 是一个灵活、可扩展的 AI Agent 框架，采用经典的 ReAct 模式实现智能任务执行。框架提供了完整的工具系统、流式响应处理、内存管理和并行执行能力。

## 核心架构

### ReAct 模式

框架采用 **Reasoning + Acting** 模式：

```
思考(think) → 分析当前状态，决定是否需要执行动作
行动(act)   → 执行具体工具操作
循环        → 重复 think-act 直到任务完成或达到最大步数
```

### 核心组件

| 组件 | 说明 |
|------|------|
| `Agent` | Agent 接口定义 |
| `BaseAgent` | 抽象基类，提供核心执行框架 |
| `ReActAgent` | ReAct 模式抽象实现 |
| `DynamicAgent` | 动态 Agent，支持工具选择、重试机制 |
| `ConfigurableDynaAgent` | 可配置 Agent，支持动态传入工具列表 |

## Agent 类型

### 1. DynamicAgent

动态 Agent，支持：
- 动态工具选择
- 流式响应处理
- 自动重试机制
- 循环检测
- 内存压缩

### 2. ConfigurableDynaAgent

可配置 Agent，扩展了 DynamicAgent：
- 支持动态传入工具列表
- Builder 模式构建
- 自动添加 TerminateTool

## 工具系统

### 内置工具

| 工具名称 | 服务组 | 功能 |
|----------|--------|------|
| `terminate` | default | 终止 Agent 执行 |
| `think` | default | 思考工具 |
| `execute` | bash | 执行 Shell 命令（跨平台） |
| `read_file` | fs | 读取文件内容 |
| `write_file` | fs | 写入文件内容 |
| `list_directory` | fs | 列出目录内容 |
| `system_error_report` | default | 系统错误报告 |

### 工具接口

```java
public interface ToolCallBiFunctionDef<I> extends BiFunction<I, ToolContext, ToolExecuteResult> {
    
    String getServiceGroup();      // 工具所属服务组
    String getName();              // 工具名称
    String getDescription();       // 工具描述
    String getParameters();        // 参数 JSON Schema
    Class<I> getInputType();       // 输入类型
    
    boolean isReturnDirect();      // 是否直接返回结果
    boolean isSelectable();        // 是否可被 LLM 选择
    
    ToolExecuteResult apply(I input, ToolContext context);  // 执行工具
    void cleanup(String planId);   // 清理资源
}
```

### 创建自定义工具

继承 `AbstractBaseTool` 创建自定义工具：

```java
public class MyCustomTool extends AbstractBaseTool<MyCustomTool.MyInput> {
    
    public static final String NAME = "my_tool";
    public static final String SERVICE_GROUP = "custom";
    
    public MyCustomTool() {
        super(NAME, "My custom tool description", MyInput.class);
        setServiceGroup(SERVICE_GROUP);
    }
    
    @Override
    public String getParameters() {
        return """
            {
              "type": "object",
              "properties": {
                "param1": {
                  "type": "string",
                  "description": "Parameter description"
                }
              },
              "required": ["param1"]
            }
            """;
    }
    
    @Override
    public ToolExecuteResult run(MyInput input) {
        // 实现工具逻辑
        return new ToolExecuteResult("Result output");
    }
    
    @Override
    public ToolStateInfo getCurrentToolStateString() {
        return new ToolStateInfo(NAME, SERVICE_GROUP, "Tool state info");
    }
    
    @lombok.Data
    public static class MyInput {
        private String param1;
    }
}
```

## 配置

### application.yml 配置

```yaml
light-ai-agent:
  # 最大执行步数
  max-steps: 20
  # 最大重试次数
  max-retries: 3
  # 详细调试模式
  debug-detail: false
  # 并行工具调用
  parallel-tool-calls: true
  # 内存限制（tokens）
  memory-limit-tokens: 8000
  # 内存压缩阈值
  memory-compression-threshold: 0.7
  # 内存保留比例
  memory-retention-ratio: 0.3
  # 默认模型
  default-model: "gpt-4"
  # 默认温度
  default-temperature: 0.7
  # 默认最大 tokens
  default-max-tokens: 4096
  # 默认 Provider ID
  default-provider-id: "openai"
  # 工具执行超时（毫秒）
  tool-execution-timeout-ms: 60000
  # 流式响应
  streaming-enabled: true
```

## 使用示例

### 快速开始

```java
@Autowired
private AgentBuilderFactory agentBuilderFactory;

public void executeTask() {
    // 创建 Agent
    ConfigurableDynaAgent agent = agentBuilderFactory.createQuickAgent(
        "MyAgent",
        "An agent for task execution"
    );
    
    // 设置任务
    agent.setNextStepPrompt("请帮我创建一个 hello.txt 文件");
    
    // 执行 Agent
    agent.run()
        .thenAccept(result -> {
            System.out.println("执行结果: " + result.getResult());
            System.out.println("状态: " + result.getState());
        });
}
```

### 使用 Builder 模式

```java
public ConfigurableDynaAgent createCustomAgent() {
    return agentBuilderFactory.createConfigurableBuilder()
        .name("FileAgent")
        .description("文件操作 Agent")
        .nextStepPrompt("执行文件操作任务")
        .model("gpt-4")
        .temperature(0.5)
        .maxSteps(10)
        .providerId("openai")
        .tool(new ReadFileTool())
        .tool(new WriteFileTool())
        .build();
}
```

### 创建带自定义工具的 Agent

```java
public ConfigurableDynaAgent createAgentWithCustomTools() {
    List<ToolCallBiFunctionDef<?>> tools = new ArrayList<>();
    tools.add(new MyCustomTool());
    tools.add(new BashExecuteTool());
    
    return agentBuilderFactory.createAgentWithTools(
        "CustomAgent",
        "Agent with custom tools",
        tools
    );
}
```

### 动态添加工具

```java
ConfigurableDynaAgent agent = agentBuilderFactory.createConfigurableBuilder()
    .name("DynamicAgent")
    .description("Agent with dynamic tools")
    .build();

// 动态添加工具
agent.addTool(new ReadFileTool());
agent.addTools(List.of(new WriteFileTool(), new BashExecuteTool()));
```

## MCP 工具集成

### 简介

Light AI Agent 支持 MCP (Model Context Protocol) 工具集成，可以自动发现并执行 MCP Server 提供的工具。

### 配置

#### 1. 添加 MCP Client 依赖

```xml
<dependency>
    <groupId>cn.lightr.ai</groupId>
    <artifactId>light-ai-mcp-client</artifactId>
    <version>1.0.0</version>
</dependency>
```

#### 2. 配置 MCP Server

**STDIO 方式（本地进程）：**

```yaml
lightr:
  ai:
    mcp:
      client:
        enabled: true
        type: SYNC
        stdio:
          connections:
            pandoc:
              command: uvx
              args:
                - mcp-pandoc
```

**SSE 方式（远程服务）：**

```yaml
lightr:
  ai:
    mcp:
      client:
        enabled: true
        type: SYNC
        sse:
          connections:
            my-server:
              url: http://localhost:8080
              sse-endpoint: /sse
```

### 使用

MCP 工具自动注入到 Agent，无需手动配置：

```java
@Autowired
private AgentBuilderFactory agentBuilderFactory;

public void executeWithMcp() {
    // 创建 Agent - MCP 工具自动可用
    ConfigurableDynaAgent agent = agentBuilderFactory.createConfigurableBuilder()
        .name("McpAgent")
        .description("Agent with MCP tools")
        .nextStepPrompt("使用 convert_contents 将 markdown 转换为 docx")
        .maxSteps(10)
        .build();

    // MCP 工具（如 convert_contents）自动在工具列表中
    agent.runWithRecording("转换文档")
        .thenAccept(result -> {
            System.out.println("结果: " + result.getResult());
        });
}
```

### 查看可用工具

```java
@GetMapping("/tools")
public Map<String, Object> getTools() {
    ToolCallbackProvider provider = agent.getToolCallbackProvider();
    
    return Map.of(
        "toolCount", provider.getToolCount(),
        "registeredTools", provider.getToolKeys(),
        "mcpTools", provider.getMcpToolCallbacks().stream()
            .map(c -> c.getToolDefinition().name())
            .toList()
    );
}
```

### MCP 工具执行原理

```
┌─────────────────────────────────────────────────────────────┐
│                    ToolCallbackProvider                      │
│  ┌──────────────────────┐  ┌──────────────────────────────┐│
│  │  Registered Tools    │  │     MCP Tools                ││
│  │  (ToolCallBiFunction)│  │  (SyncMcpToolCallbackProvider)││
│  │  - think             │  │  - convert_contents          ││
│  │  - write_file        │  │  - other_mcp_tools           ││
│  │  - bash-execute      │  │                              ││
│  └──────────────────────┘  └──────────────────────────────┘│
│                              ↓                               │
│                    getToolCallbacks()                        │
│                    合并返回所有工具                           │
└─────────────────────────────────────────────────────────────┘
```

MCP 工具通过 `ToolCallback.call(arguments)` 直接执行，无需额外的处理层。

## 执行状态

Agent 执行过程中可能的状态：

| 状态 | 说明 |
|------|------|
| `IDLE` | 空闲状态 |
| `RUNNING` | 正在执行 |
| `FINISHED` | 执行完成 |
| `INTERRUPTED` | 执行中断 |
| `ERROR` | 执行错误 |
| `BLOCKED` | 执行阻塞 |

## 核心特性

### 1. 流式响应处理

支持 LLM 流式响应，实时处理工具调用：

```java
// 内部使用 internalToolExecutionEnabled(false)
// 防止 Spring AI 自动执行工具，由 Agent 控制执行流程
ChatRequest request = ChatRequest.builder()
    .internalToolExecutionEnabled(false)
    .build();
```

### 2. 内存管理

自动内存压缩，防止对话历史过长：

- 达到阈值时自动压缩
- 保留关键历史信息
- 支持强制压缩打破循环

### 3. 循环检测

智能循环检测，避免误判：

| 检测规则 | 说明 |
|----------|------|
| **辅助工具排除** | `think`、`terminate`、`system_*` 不计入循环 |
| **相同参数检测** | 相同工具 + 相同参数重复 3 次触发 |
| **相同结果检测** | 连续 3 次完全相同的结果触发 |

```java
// 辅助工具白名单 - 合理使用不算循环
private boolean isAuxiliaryTool(String toolName) {
    return toolName.equals("think") ||
           toolName.equals("terminate") ||
           toolName.startsWith("system_");
}
```

- 检测到循环后自动压缩内存
- 保留关键信息，打破无效循环

### 4. 并行执行

支持并行执行多个工具：

```java
if (parallelExecutionService.canExecuteParallel(toolCalls)) {
    return parallelExecutionService.executeToolsInParallel(toolCalls, toolContextMap, context);
}
```

### 5. 中断支持

支持 Agent 执行中断：

```java
agentInterruptionHelper.checkInterruptionAndContinue(rootPlanId);
```

### 6. 执行过程记录

框架提供了完整的执行过程记录系统，支持前端实时展示执行过程：

#### 数据结构

```
┌─────────────────────────────────────────────────────────────┐
│                  PlanExecutionRecord (计划层)                │
│  - planId, title, userRequest, summary                       │
│  - startTime, endTime, completed                             │
│  └───────────────────────────────────────────────────────────│
│  │ agentExecutionRecords: List<AgentExecutionRecord>         │
│  └───────────────────────────────────────────────────────────│
│    └────────────────────────────────────────────────────────┐│
│    │          AgentExecutionRecord (Agent层)                 ││
│    │  - agentId, agentName, agentRequest                     ││
│    │  - maxSteps, currentStep, status                        ││
│    │  └─────────────────────────────────────────────────────││
│    │  │ thinkActSteps: List<ThinkActRecord>                  ││
│    │  └─────────────────────────────────────────────────────││
│    │    └───────────────────────────────────────────────────┐│
│    │    │        ThinkActRecord (Think-Act层)                ││
│    │    │  - thinkInput, thinkOutput                         ││
│    │    │  - inputTokenCount, outputTokenCount               ││
│    │    │  └────────────────────────────────────────────────││
│    │    │  │ actToolInfoList: List<ActToolInfo>              ││
│    │    │  └────────────────────────────────────────────────││
│    │    │    └──────────────────────────────────────────────┐│
│    │    │    │    ActToolInfo (工具调用层)                    ││
│    │    │    │  - name, parameters, result                   ││
│    │    │    │  - toolCallId, startTime, endTime             ││
│    │    │    └──────────────────────────────────────────────┘│
│    │    └───────────────────────────────────────────────────┘│
│    └────────────────────────────────────────────────────────┘│
└─────────────────────────────────────────────────────────────┘
```

#### 核心接口

| 方法 | 作用 | 调用时机 |
|------|------|----------|
| `recordPlanExecutionStart` | 记录计划开始 | 任务开始时 |
| `recordAgentExecutionStart` | 记录 Agent 开始 | Agent 创建时 |
| `recordThinkingStart` | 记录思考开始 | LLM 调用前 |
| `recordThinkingCompletion` | 记录思考完成 | LLM 响应后 |
| `recordToolCall` | 记录工具调用 | 工具调用前 |
| `recordToolResult` | 记录工具结果 | 工具执行后 |
| `recordAgentExecutionCompletion` | 记录 Agent 完成 | Agent 结束时 |
| `recordPlanCompletion` | 记录计划完成 | 任务结束时 |

#### 使用示例

```java
@Autowired
private AgentBuilderFactory agentBuilderFactory;

@Autowired
private PlanExecutionRecorder recorder;

public void executeTaskWithRecording() {
    // 创建 Agent (自动注入 Recorder)
    ConfigurableDynaAgent agent = agentBuilderFactory.createQuickAgent(
        "MyAgent",
        "An agent for task execution"
    );

    // 使用带记录的执行方法
    agent.runWithRecording("请帮我创建一个 hello.txt 文件")
        .thenAccept(result -> {
            // 获取执行记录
            AgentExecutionRecord record = recorder.getAgentExecutionRecord(
                agent.getCurrentPlanId(),
                agent.getId()
            );
            
            // 前端展示执行过程
            for (ThinkActRecord step : record.getThinkActSteps()) {
                System.out.println("Think: " + step.getThinkOutput());
                for (ActToolInfo tool : step.getActToolInfoList()) {
                    System.out.println("Tool: " + tool.getName() + " -> " + tool.getResult());
                }
            }
        });
}

// 查询历史执行记录
public void queryExecutionHistory(String planId) {
    PlanExecutionRecord planRecord = recorder.getPlanExecutionRecord(planId);
    
    // 获取 Token 统计
    Integer totalTokens = planRecord.getTotalTokenCount();
    
    // 获取执行时长
    Long duration = planRecord.getDuration();
    
    // 获取所有 Agent 执行记录
    for (AgentExecutionRecord agentRecord : planRecord.getAgentExecutionRecords()) {
        System.out.println("Agent: " + agentRecord.getAgentName());
        System.out.println("Steps: " + agentRecord.getThinkActStepCount());
    }
}
```

#### 前端展示字段

| 字段 | 类型 | 说明 |
|------|------|------|
| `planId` | String | 计划唯一 ID |
| `agentName` | String | Agent 名称 |
| `thinkInput` | String | LLM 输入提示 |
| `thinkOutput` | String | LLM 输出内容 |
| `toolName` | String | 工具名称 |
| `toolParameters` | String | 工具参数 (JSON) |
| `toolResult` | String | 工具执行结果 |
| `inputTokenCount` | Integer | 输入 Token 数 |
| `outputTokenCount` | Integer | 输出 Token 数 |
| `startTime` | Long | 开始时间戳 |
| `endTime` | Long | 结束时间戳 |
| `status` | Enum | 执行状态 |

## 会话管理

### 简介

AgentBuilderFactory 支持会话级别的上下文管理，通过 `sessionId()` 方法集成 light-ai-chat-memory 实现对话历史持久化。

### 核心特性

| 特性 | 说明 |
|------|------|
| **上下文持久化** | 对话历史自动保存到 ChatMemoryService |
| **历史恢复** | 设置 sessionId 后自动加载之前的对话上下文 |
| **会话隔离** | 不同 sessionId 之间完全隔离 |
| **临时 Agent** | 每次请求创建新 Agent，执行后销毁 |

### 使用方式

```java
@Autowired
private AgentBuilderFactory agentBuilderFactory;

@Autowired
private ChatMemoryService chatMemoryService;

String sessionId = "user-session-123";

// 创建 Agent 并加载历史上下文
ConfigurableDynaAgent agent = agentBuilderFactory.createConfigurableBuilder()
    .name("SessionAgent")
    .description("Agent with session context")
    .sessionId(sessionId)  // 自动加载历史
    .nextStepPrompt("请帮我创建一个 hello.txt 文件")
    .build();

// 执行任务
AgentExecResult result = agent.runWithRecording("创建文件").join();

// 保存历史到 ChatMemoryService
chatMemoryService.addMessages(sessionId, agent.getAgentMessages()).block();

// 第二次请求（同一会话，保持上下文）
ConfigurableDynaAgent agent2 = agentBuilderFactory.createConfigurableBuilder()
    .name("SessionAgent")
    .sessionId(sessionId)  // Agent 会知道之前创建的文件
    .nextStepPrompt("读取刚才创建的文件内容")
    .build();

agent2.runWithRecording("读取文件").join();
chatMemoryService.addMessages(sessionId, agent2.getAgentMessages()).block();
```

### 配置

添加 light-ai-chat-memory 依赖：

```xml
<dependency>
    <groupId>cn.lightr.ai</groupId>
    <artifactId>light-ai-chat-memory</artifactId>
    <version>1.0.0</version>
</dependency>
```

ChatMemoryService 会自动注入到 AgentBuilderFactory。

### 架构图

```
┌─────────────────────────────────────────────────────────────┐
│                    AgentBuilderFactory                       │
├─────────────────────────────────────────────────────────────┤
│                                                              │
│  .sessionId(sessionId)                                       │
│      ↓                                                       │
│  build() 时:                                                 │
│  1. chatMemoryService.getHistory(sessionId)  ← 加载历史      │
│  2. agent.setAgentMessages(history)                          │
│  3. agent.setConversationId(sessionId)                       │
│      ↓                                                       │
│  返回 Agent (已恢复上下文)                                    │
│                                                              │
│  执行完成后:                                                  │
│  chatMemoryService.addMessages(sessionId, messages) ← 保存   │
└─────────────────────────────────────────────────────────────┘
```

## 依赖

```xml
<dependency>
    <groupId>cn.lightr.ai</groupId>
    <artifactId>light-ai-agent</artifactId>
    <version>1.0.0</version>
</dependency>
```

## 架构图

```
┌─────────────────────────────────────────────────────────────┐
│                      ConfigurableDynaAgent                   │
├─────────────────────────────────────────────────────────────┤
│  ┌─────────────────────────────────────────────────────┐    │
│  │                    DynamicAgent                      │    │
│  │  ┌─────────────────────────────────────────────┐     │    │
│  │  │                 ReActAgent                   │     │    │
│  │  │  ┌─────────────────────────────────────┐     │     │    │
│  │  │  │              BaseAgent               │     │     │    │
│  │  │  │  - run()                             │     │     │    │
│  │  │  │  - runWithRecording()                │     │     │    │
│  │  │  │  - step()                            │     │     │    │
│  │  │  │  - think()                           │     │     │    │
│  │  │  │  - act()                             │     │     │    │
│  │  │  └─────────────────────────────────────┘     │     │    │
│  │  │  - executeWithRetry()                        │     │    │
│  │  │  - processTools()                            │     │    │
│  │  │  - executeMcpTool()  ← MCP工具执行           │     │    │
│  │  │  - isLoopDetected()  ← 智能循环检测          │     │    │
│  │  └─────────────────────────────────────────────┘     │    │
│  │  - configurable tools                              │    │
│  │  - dynamic tool registration                       │    │
│  │  - execution recorder integration                  │    │
│  └─────────────────────────────────────────────────────┘    │
├─────────────────────────────────────────────────────────────┤
│                     Supporting Services                      │
│  ┌─────────────────┐ ┌─────────────────┐ ┌───────────────┐ │
│  │ StreamingHandler│ │ MemoryLimitService│ │ ParallelExec │ │
│  └─────────────────┘ └─────────────────┘ └───────────────┘ │
├─────────────────────────────────────────────────────────────┤
│                   Execution Recorder                         │
│  ┌───────────────────────────────────────────────────────┐  │
│  │            PlanExecutionRecorder                       │  │
│  │  ┌───────────────┐ ┌───────────────┐ ┌──────────────┐ │  │
│  │  │PlanRecord     │ │AgentRecord    │ │ThinkActRecord│ │  │
│  │  └───────────────┘ └───────────────┘ └──────────────┘ │  │
│  │  ┌───────────────┐                                     │  │
│  │  │ActToolInfo    │  (用于前端实时展示执行过程)          │  │
│  │  └───────────────┘                                     │  │
│  └───────────────────────────────────────────────────────┘  │
├─────────────────────────────────────────────────────────────┤
│                       Tool System                            │
│  ┌───────────────────────────────────────────────────────┐  │
│  │              ToolCallbackProvider                      │  │
│  │  ┌─────────────────────────────────────────────────┐  │  │
│  │  │            本地工具 (ToolCallBiFunctionDef)      │  │  │
│  │  │  ┌─────────┐ ┌─────────┐ ┌─────────┐ ┌─────────┐ │  │  │
│  │  │  │Terminate│ │  Think  │ │  Bash   │ │  File   │ │  │  │
│  │  │  └─────────┘ └─────────┘ └─────────┘ └─────────┘ │  │  │
│  │  └─────────────────────────────────────────────────┘  │  │
│  │  ┌─────────────────────────────────────────────────┐  │  │
│  │  │          MCP 工具 (SyncMcpToolCallbackProvider) │  │  │
│  │  │  ┌─────────────────┐ ┌───────────────────────┐  │  │  │
│  │  │  │ convert_contents│ │  other_mcp_tools     │  │  │  │
│  │  │  └─────────────────┘ └───────────────────────┘  │  │  │
│  │  └─────────────────────────────────────────────────┘  │  │
│  │                    ↓ getToolCallbacks()               │  │
│  │              合并返回所有可用工具                       │  │
│  └───────────────────────────────────────────────────────┘  │
└─────────────────────────────────────────────────────────────┘
```

## 相关文档

- [Agent核心逻辑详解](docs/Agent核心逻辑详解.md)
- [工具系统架构文档](docs/工具系统架构文档.md)

## License

Apache License 2.0