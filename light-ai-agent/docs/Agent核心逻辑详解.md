# Light-AI-Agent 核心逻辑详解

## 目录

1. [架构设计理念](#1-架构设计理念)
2. [类层次结构](#2-类层次结构)
3. [核心状态管理](#3-核心状态管理)
4. [执行流程详解](#4-执行流程详解)
5. [ReAct 模式实现](#5-react-模式实现)
6. [DynamicAgent 核心逻辑](#6-dynamicagent-核心逻辑)
7. [关键设计决策](#7-关键设计决策)
8. [完整调用链示例](#8-完整调用链示例)

---

## 1. 架构设计理念

### 1.1 为什么采用分层架构？

Light-AI-Agent 采用经典的三层继承架构，遵循 **模板方法模式**：

```
Agent (接口)
    │
BaseAgent (抽象基类)
    │  └── 提供执行框架、状态管理、异常处理
    │
ReActAgent (抽象类)
    │  └── 实现 ReAct 模式 (think + act)
    │
DynamicAgent (具体类)
    │  └── 实现具体的工具调用逻辑
    │
ConfigurableDynaAgent (具体类)
       └── 支持动态工具配置
```

**设计原因：**

| 层级 | 职责 | 为什么这样设计？ |
|------|------|-----------------|
| Agent | 定义契约 | 接口隔离，便于测试和扩展 |
| BaseAgent | 执行框架 | 复用通用逻辑（状态管理、递归执行、异常处理） |
| ReActAgent | 行为模式 | 实现 ReAct 算法，分离思考和行动 |
| DynamicAgent | 具体实现 | 处理 LLM 调用、工具执行等具体逻辑 |

### 1.2 为什么选择 ReAct 模式？

**ReAct = Reasoning + Acting**

传统 Agent 的问题：
- 直接调用工具，缺乏思考过程
- 容易陷入无效循环
- 无法处理复杂的多步骤任务

ReAct 模式的优势：
```
Think（思考）→ Act（行动）→ Observe（观察）→ Think → ...
```

每次行动前先思考，根据观察结果调整下一步行动。

---

## 2. 类层次结构

### 2.1 Agent 接口

```java
public interface Agent {
    String getId();              // 唯一标识
    String getName();            // 名称
    String getDescription();     // 描述
    AgentState getState();       // 当前状态
    void clearUp(String planId); // 清理资源
}
```

**为什么这样设计？**
- 最小接口原则：只定义必要的方法
- 便于 Mock 测试
- 支持多种 Agent 实现

### 2.2 BaseAgent 抽象类

```java
public abstract class BaseAgent implements Agent {
    
    // ==================== 核心状态 ====================
    protected final String id;
    protected final String name;
    protected AgentState state = AgentState.IDLE;
    protected int currentStep = 0;
    
    // ==================== 执行入口 ====================
    public CompletableFuture<AgentExecResult> run() {
        currentStep = 0;
        state = AgentState.RUNNING;
        List<AgentExecResult> results = new ArrayList<>();

        return runStepRecursive(1, results)
            .exceptionally(e -> handleExceptionWithSystemErrorReport(e, results))
            .thenApply(finalResult -> {
                state = finalResult.getState();
                return finalResult;
            });
    }

    // ==================== 递归执行 ====================
    protected CompletableFuture<AgentExecResult> runStepRecursive(
            int stepNum, List<AgentExecResult> results) {
        
        // 1. 检查是否达到最大步数
        if (stepNum > properties.getMaxSteps()) {
            String summary = generateFinalSummary();
            return terminateWithSummary(summary);
        }

        currentStep = stepNum;
        log.info("Agent {} executing step {}/{}", name, currentStep, maxSteps);

        // 2. 执行单步
        return step().thenCompose(stepResult -> {
            
            // 3. 检查是否终止状态
            if (stepResult.getState().isTerminal()) {
                return CompletableFuture.completedFuture(stepResult);
            }

            // 4. 继续下一步
            results.add(stepResult);
            return runStepRecursive(stepNum + 1, results);
        });
    }

    // ==================== 抽象方法 ====================
    protected abstract CompletableFuture<AgentExecResult> step();
    protected abstract String generateFinalSummary();
}
```

**关键设计点：**

1. **为什么用递归而不是循环？**
   ```java
   // 递归优势：
   // 1. 每步都是独立的 CompletableFuture，便于异步处理
   // 2. 可以在任何步骤中断（通过 TaskInterruptedException）
   // 3. 便于收集每步结果
   
   return step().thenCompose(stepResult -> {
       if (isTerminal(stepResult)) {
           return completedFuture(stepResult);
       }
       return runStepRecursive(stepNum + 1, results);
   });
   ```

2. **为什么用 CompletableFuture？**
   - 支持异步执行
   - 便于并行工具调用
   - 支持超时和中断

3. **为什么在 BaseAgent 而不是子类处理异常？**
   ```java
   .exceptionally(e -> handleExceptionWithSystemErrorReport(e, results))
   ```
   - 统一异常处理，避免重复代码
   - 确保异常不会导致 Agent 卡死
   - 记录异常上下文便于调试

### 2.3 ReActAgent 抽象类

```java
public abstract class ReActAgent extends BaseAgent {

    // ==================== 核心抽象方法 ====================
    protected abstract boolean think();  // 思考：决定是否行动
    protected abstract CompletableFuture<AgentExecResult> act();  // 行动：执行具体操作

    // ==================== 步骤实现 ====================
    @Override
    protected CompletableFuture<AgentExecResult> step() {
        try {
            // Think 阶段
            boolean shouldAct = think();

            if (!shouldAct) {
                // 思考完成，无需行动
                return CompletableFuture.completedFuture(
                    new AgentExecResult("Thinking complete", AgentState.RUNNING));
            }

            // Act 阶段
            return act();

        } catch (TaskInterruptedException e) {
            return CompletableFuture.completedFuture(
                new AgentExecResult("Interrupted", AgentState.INTERRUPTED));
        }
    }
}
```

**为什么这样设计？**

```
┌─────────────────────────────────────────────────────────────┐
│                        step()                                │
│  ┌─────────────────┐              ┌─────────────────────┐   │
│  │    think()      │              │       act()         │   │
│  │                 │              │                     │   │
│  │ 调用 LLM        │─── true ───▶ │ 执行工具            │   │
│  │ 分析是否需要    │              │ 处理结果            │   │
│  │ 工具调用        │─── false ──▶ │ 返回 RUNNING        │   │
│  └─────────────────┘              └─────────────────────┘   │
└─────────────────────────────────────────────────────────────┘
```

**设计优势：**
- 清晰的职责分离
- think() 可以独立测试
- act() 可以独立测试
- 便于扩展（如添加 observe() 阶段）

---

## 3. 核心状态管理

### 3.1 AgentState 枚举

```java
public enum AgentState {
    IDLE,        // 空闲，未启动
    RUNNING,     // 运行中
    FINISHED,    // 正常完成
    INTERRUPTED, // 被中断
    ERROR,       // 出错
    BLOCKED      // 阻塞（如循环检测）
}
```

**状态转换图：**

```
                    ┌─────────┐
                    │  IDLE   │
                    └────┬────┘
                         │ run()
                         ▼
                    ┌─────────┐
            ┌──────▶│ RUNNING │◀──────┐
            │       └────┬────┘       │
            │            │            │
            │   ┌────────┴────────┐   │
            │   ▼                 ▼   │
       ┌────────┐           ┌─────────┐
       │FINISHED│           │INTERRUPT│
       └────────┘           └─────────┘
            │   ▲                 ▲
            │   │                 │
            │   └────────┬────────┘
            │            │
            │       ┌────┴────┐
            └───────│  ERROR  │
                    └─────────┘
```

### 3.2 AgentExecResult

```java
public class AgentExecResult {
    private String result;                    // 结果内容
    private AgentState state;                 // 最终状态
    private List<AgentExecResult> results;    // 每步结果

    // 便捷工厂方法
    public static AgentExecResult finished(String result);
    public static AgentExecResult interrupted(String result);
    public static AgentExecResult error(String result);

    // 是否终止状态
    public boolean isTerminal() {
        return state == FINISHED || state == INTERRUPTED || 
               state == ERROR || state == BLOCKED;
    }
}
```

**为什么需要 results 列表？**
- 记录每步执行结果，便于调试
- 支持结果回溯
- 便于生成最终摘要

---

## 4. 执行流程详解

### 4.1 完整执行流程

```
用户请求: "写一篇春天的作文到1.txt"
            │
            ▼
┌───────────────────────────────────────────────────────────────┐
│ 1. BaseAgent.run()                                            │
│    ├── state = RUNNING                                        │
│    └── runStepRecursive(1, [])                                │
└───────────────────────────────────────────────────────────────┘
            │
            ▼
┌───────────────────────────────────────────────────────────────┐
│ 2. runStepRecursive(1)                                        │
│    ├── 检查: stepNum(1) <= maxSteps(10) ✓                    │
│    └── step()                                                 │
└───────────────────────────────────────────────────────────────┘
            │
            ▼
┌───────────────────────────────────────────────────────────────┐
│ 3. ReActAgent.step()                                          │
│    ├── think()                                                │
│    │   ├── 构建消息 [System + User]                           │
│    │   ├── 调用 LLM                                           │
│    │   └── 返回 true (有工具调用)                             │
│    │                                                          │
│    └── act()                                                  │
│        └── processTools([fs-write_file])                      │
└───────────────────────────────────────────────────────────────┘
            │
            ▼
┌───────────────────────────────────────────────────────────────┐
│ 4. processTools()                                             │
│    ├── 循环检测: isLoopDetected()?                           │
│    ├── 构建上下文: ToolContext                               │
│    └── 执行工具: parallelExecutionService.executeSingleTool  │
└───────────────────────────────────────────────────────────────┘
            │
            ▼
┌───────────────────────────────────────────────────────────────┐
│ 5. WriteFileTool.run()                                        │
│    ├── 解析参数: file_path, content                          │
│    ├── 执行: Files.writeString(path, content)                │
│    └── 返回: "✅ SUCCESS: Wrote 642 bytes"                   │
└───────────────────────────────────────────────────────────────┘
            │
            ▼
┌───────────────────────────────────────────────────────────────┐
│ 6. 结果处理                                                   │
│    ├── addToolResultsToMessages()                            │
│    │   └── 添加工具结果到消息历史                            │
│    │                                                          │
│    └── 检查 isReturnDirect()?                                │
│        ├── true → 返回 FINISHED                              │
│        └── false → 返回 RUNNING                              │
└───────────────────────────────────────────────────────────────┘
            │
            ▼
┌───────────────────────────────────────────────────────────────┐
│ 7. runStepRecursive(2) [下一轮]                              │
│    ├── think()                                                │
│    │   ├── 消息: [System + ToolResult + User]               │
│    │   ├── LLM 决定调用 terminate                           │
│    │   └── 返回 true                                         │
│    │                                                          │
│    └── act()                                                  │
│        ├── processTools([terminate])                         │
│        └── TerminateTool.isReturnDirect() = true            │
│            └── 返回 FINISHED                                  │
└───────────────────────────────────────────────────────────────┘
            │
            ▼
┌───────────────────────────────────────────────────────────────┐
│ 8. 最终结果                                                   │
│    └── AgentExecResult(                                       │
│           result: "File written successfully",               │
│           state: FINISHED                                     │
│        )                                                      │
└───────────────────────────────────────────────────────────────┘
```

---

## 5. ReAct 模式实现

### 5.1 think() 方法详解

```java
protected boolean think() {
    // 1. 检查中断
    if (agentInterruptionHelper != null &&
        !agentInterruptionHelper.checkInterruptionAndContinue(getRootPlanId())) {
        throw new TaskInterruptedException("Agent thinking interrupted");
    }

    // 2. 带重试的执行
    return executeWithRetry(properties.getMaxRetries());
}

protected boolean executeWithRetry(int maxRetries) {
    int attempt = 0;
    
    while (attempt < maxRetries) {
        attempt++;
        
        try {
            // ==================== 构建消息 ====================
            Message systemMessage = getThinkMessage();      // 系统提示
            Message userMessage = getNextStepWithEnvMessage(); // 用户输入

            List<Message> allMessages = new ArrayList<>();
            allMessages.add(systemMessage);      // 1. System (必须第一位)
            allMessages.addAll(agentMessages);   // 2. 历史消息（工具结果）
            allMessages.add(userMessage);        // 3. 当前任务

            // ==================== 内存压缩 ====================
            agentMessages = conversationMemoryLimitService
                .checkAndCompressIfNeeded(agentMessages);

            // ==================== 构建请求 ====================
            ChatRequest request = ChatRequest.builder()
                .messages(reqMessages)
                .toolCallbacks(getToolCallList())
                .internalToolExecutionEnabled(false)  // ⭐ 关键！
                .build();

            // ==================== 调用 LLM ====================
            agentStreamingResult = streamingResponseHandler
                .processStreamChunks(aiClient.chatStream(request), ...);

            // ==================== 检查工具调用 ====================
            if (agentStreamingResult.hasToolCalls()) {
                return true;  // 有工具调用，需要 act()
            }

            // LLM 只返回文本，没有工具调用
            // 可能需要重试或终止

        } catch (Exception e) {
            if (isRetryableException(e) && attempt < maxRetries) {
                Thread.sleep(calculateBackoffDelay(attempt));
                continue;
            }
        }
    }
    
    return false;
}
```

**关键设计点：**

#### internalToolExecutionEnabled(false) 的作用

```java
.internalToolExecutionEnabled(false)
```

**为什么设置为 false？**

| 模式 | 行为 | 问题 |
|------|------|------|
| true (默认) | Spring AI 自动执行工具 | 无法控制执行流程，无法做循环检测 |
| false | Spring AI 只返回工具调用请求 | Agent 完全控制工具执行 |

**对比示例：**

```
// internalToolExecutionEnabled = true (Spring AI 自动执行)
LLM 响应 → Spring AI 自动执行工具 → 返回工具结果
                      ↑
                    无法干预

// internalToolExecutionEnabled = false (Agent 控制)
LLM 响应 → 返回 ToolCall 对象 → Agent 决定是否执行 → 执行工具
                  ↑                            ↑
              可以检查                      可以做循环检测
```

### 5.2 act() 方法详解

```java
protected CompletableFuture<AgentExecResult> act() {
    // 检查是否有工具调用
    if (agentStreamingResult == null || !agentStreamingResult.hasToolCalls()) {
        return CompletableFuture.completedFuture(
            new AgentExecResult("No tool calls", AgentState.RUNNING));
    }

    return processTools(agentStreamingResult.getToolCalls());
}

protected CompletableFuture<AgentExecResult> processTools(
        List<AssistantMessage.ToolCall> toolCalls) {

    // ==================== 循环检测 ====================
    if (isLoopDetected(toolCalls)) {
        // 强制终止，避免无限循环
        return CompletableFuture.completedFuture(
            new AgentExecResult("Loop detected", AgentState.FINISHED));
    }

    // ==================== 构建上下文 ====================
    ToolContext context = ToolContext.builder()
        .planId(getCurrentPlanId())
        .rootPlanId(getRootPlanId())
        .build();

    // ==================== 执行工具 ====================
    if (parallelExecutionService.canExecuteParallel(toolCalls)) {
        // 并行执行多个工具
        return parallelExecutionService.executeToolsInParallel(...)
            .thenApply(results -> {
                addToolResultsToMessages(toolCalls, results);
                
                // 检查是否需要终止
                for (ToolCall tc : toolCalls) {
                    if (toolCtx.getFunctionInstance().isReturnDirect()) {
                        return new AgentExecResult(output, AgentState.FINISHED);
                    }
                }
                return new AgentExecResult(output, AgentState.RUNNING);
            });
    } else {
        // 串行执行
        return executeToolsSequentially(toolCalls, ...);
    }
}
```

---

## 6. DynamicAgent 核心逻辑

### 6.1 循环检测机制

**为什么需要循环检测？**

LLM 可能会重复调用同一工具：
```
Step 1: fs-write_file → 成功
Step 2: fs-write_file → 成功（重复！）
Step 3: fs-write_file → 成功（重复！）
...
```

**检测逻辑：**

```java
protected final List<String> recentToolNames = new ArrayList<>();

protected boolean isLoopDetected(List<ToolCall> toolCalls) {
    if (!toolCalls.isEmpty()) {
        String currentTool = toolCalls.get(0).name();
        recentToolNames.add(currentTool);

        // 保持最近 5 个工具名
        if (recentToolNames.size() > 5) {
            recentToolNames.remove(0);
        }

        // 检查同一工具是否连续调用 3+ 次
        int sameToolCount = 0;
        for (int i = recentToolNames.size() - 1; i >= 0; i--) {
            if (recentToolNames.get(i).equals(currentTool)) {
                sameToolCount++;
            } else {
                break;  // 遇到不同工具，停止计数
            }
        }

        if (sameToolCount >= 3) {
            log.warn("Tool {} called {} times - loop detected", 
                currentTool, sameToolCount);
            return true;
        }
    }
    return false;
}
```

**示例：**

```
recentToolNames = ["fs-write_file", "fs-write_file", "fs-write_file"]
                                                        ↑
                                                   连续 3 次相同
                                                   → 检测到循环
```

### 6.2 消息管理

```java
protected List<Message> agentMessages = new ArrayList<>();

private void addToolResultsToMessages(
        List<ToolCall> toolCalls, 
        List<ToolExecuteResult> results) {
    
    StringBuilder toolResultSummary = new StringBuilder("Tool execution results:\n");

    for (int i = 0; i < toolCalls.size(); i++) {
        toolResultSummary.append("- Tool: ").append(toolCalls.get(i).name()).append("\n");
        toolResultSummary.append("  Result: ").append(results.get(i).getOutput()).append("\n");
    }

    // 作为 UserMessage 添加
    agentMessages.add(new UserMessage(toolResultSummary.toString()));
}
```

**为什么工具结果作为 UserMessage？**

Spring AI 1.1.2 的限制：
- `AssistantMessage` 构造函数是 protected
- `ToolResponseMessage` 构造函数是 protected

解决方案：
```java
// 标准做法（Spring AI 1.1.2 不支持）
agentMessages.add(new ToolResponseMessage(toolCallId, toolResult));

// 变通方案
agentMessages.add(new UserMessage("Tool result: " + toolResult));
```

### 6.3 系统提示词

```java
protected Message getThinkMessage() {
    String systemPrompt = """
        <system-reminder>
        System Information:
        OS: %s %s (%s)
        Current Date: %s

        %s  // 工具列表

        CRITICAL INSTRUCTIONS:
        1. You MUST use tools to accomplish tasks
        2. After task is COMPLETE, call 'terminate' tool
        3. DO NOT repeat the same action

        Workflow:
        1. Analyze request → 2. Execute tool → 3. Call terminate
        </system-reminder>
        """;

    return new SystemMessage(systemPrompt);
}
```

**设计要点：**
- 使用 XML 标签包裹，便于 LLM 区分
- 包含系统信息（OS、日期）
- 明确的工作流程指引
- 强调终止条件

---

## 7. 关键设计决策

### 7.1 为什么使用抽象类而不是接口？

```
接口 vs 抽象类：

┌─────────────────────────────────────────────────────────┐
│ 接口优点                    │ 抽象类优点                │
├─────────────────────────────┼───────────────────────────┤
│ 多实现                      │ 共享代码                  │
│ 更灵活                      │ 状态管理                  │
│ 易于测试                    │ 默认实现                  │
└─────────────────────────────┴───────────────────────────┘

选择：抽象类
原因：Agent 需要管理状态（stepNum, state, messages）
```

### 7.2 为什么 step() 返回 CompletableFuture？

```java
protected abstract CompletableFuture<AgentExecResult> step();
```

**原因：**
1. **支持异步工具执行**
   ```java
   return parallelExecutionService.executeToolsInParallel(...)
       .thenApply(results -> ...);
   ```

2. **支持超时控制**
   ```java
   step()
       .orTimeout(30, TimeUnit.SECONDS)
       .exceptionally(e -> handleTimeout(e));
   ```

3. **支持链式调用**
   ```java
   return step()
       .thenCompose(result -> runStepRecursive(stepNum + 1));
   ```

### 7.3 为什么工具执行后检查 isReturnDirect()？

```java
for (ToolCall tc : toolCalls) {
    if (toolCtx.getFunctionInstance().isReturnDirect()) {
        return new AgentExecResult(output, AgentState.FINISHED);
    }
}
```

**isReturnDirect() 的作用：**

| 工具 | isReturnDirect | 行为 |
|------|---------------|------|
| TerminateTool | true | 立即终止 Agent |
| WriteFileTool | false | 继续下一轮 |
| BashExecuteTool | false | 继续下一轮 |

**设计原因：**
- TerminateTool 表示任务完成
- 其他工具执行后可能还有后续步骤
- Agent 需要根据工具类型决定是否继续

### 7.4 为什么需要 maxSteps？

```java
if (stepNum > properties.getMaxSteps()) {
    String summary = generateFinalSummary();
    return terminateWithSummary(summary);
}
```

**原因：**
1. **防止无限循环**
   - LLM 可能陷入死循环
   - 循环检测可能失效

2. **资源限制**
   - 避免消耗过多 token
   - 控制执行时间

3. **用户体验**
   - 给用户明确的结束
   - 而不是无限等待

---

## 8. 完整调用链示例

### 8.1 用户请求: "写一篇春天的作文到1.txt"

```
┌────────────────────────────────────────────────────────────────┐
│ 调用栈                                                          │
├────────────────────────────────────────────────────────────────┤
│ BaseAgent.run()                                                 │
│   └── runStepRecursive(1, [])                                  │
│         └── ReActAgent.step()                                   │
│               ├── think()                                       │
│               │     └── executeWithRetry(3)                    │
│               │           ├── buildMessages()                  │
│               │           ├── aiClient.chatStream()            │
│               │           └── streamingResponseHandler.process │
│               │                 └── 返回 AgentStreamingResult  │
│               │                       ├── hasToolCalls: true   │
│               │                       └── toolCalls: [fs-write_file]│
│               │                                                 │
│               └── act()                                         │
│                     └── processTools([fs-write_file])          │
│                           ├── isLoopDetected(): false          │
│                           ├── buildToolContext()               │
│                           └── parallelExecutionService         │
│                                 └── executeSingleTool()        │
│                                       └── WriteFileTool.run()  │
│                                             ├── 解析参数        │
│                                             ├── Files.writeString│
│                                             └── 返回结果        │
│                                   └── addToolResultsToMessages │
│                                   └── 检查 isReturnDirect: false│
│                                   └── 返回 RUNNING              │
│                                                                 │
│ runStepRecursive(2, [result1])                                  │
│   └── step()                                                    │
│       ├── think()                                               │
│       │     └── 消息: [System + "Tool result..." + User]       │
│       │     └── LLM 选择 terminate 工具                        │
│       │                                                         │
│       └── act()                                                 │
│             └── processTools([terminate])                      │
│                   └── TerminateTool.run()                      │
│                   └── isReturnDirect: true                     │
│                   └── 返回 FINISHED                             │
│                                                                 │
│ 返回 AgentExecResult("File written successfully", FINISHED)    │
└────────────────────────────────────────────────────────────────┘
```

### 8.2 关键日志输出

```
Agent WebAgent executing step 1/10
Attempt 1/3: Executing agent thinking
Message history: 2 messages (0 from history)
Agent WebAgent requested 1 tools: [fs-write_file]
Writing to file: 1.txt (mode: write, encoding: UTF-8)
File written successfully: 642 bytes, 17 lines
Added tool results to history (1 messages total)

Agent WebAgent executing step 2/10
Attempt 1/3: Executing agent thinking
Message history: 3 messages (1 from history)
Agent WebAgent requested 1 tools: [terminate]
Tool terminate indicated return-direct, agent should terminate
Agent WebAgent execution completed with state: FINISHED
```

---

## 总结

| 设计点 | 决策 | 原因 |
|--------|------|------|
| 类层次 | 三层继承 | 职责分离，代码复用 |
| 执行模式 | ReAct | 思考+行动，更智能 |
| 异步返回 | CompletableFuture | 支持并行、超时 |
| 工具控制 | internalToolExecutionEnabled=false | Agent 完全控制 |
| 循环检测 | 工具名连续计数 | 避免无限循环 |
| 状态管理 | 枚举 + 结果列表 | 便于追踪和调试 |
| 消息格式 | UserMessage 变通 | 绕过 Spring AI 限制 |

这套设计使 Light-AI-Agent 具备了：
- **可控性**：完全控制工具执行流程
- **鲁棒性**：异常处理、循环检测、超时控制
- **可扩展性**：清晰的抽象层次，便于添加新功能
- **可观测性**：详细日志、状态追踪、结果收集