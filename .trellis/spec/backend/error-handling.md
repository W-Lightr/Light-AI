# Error Handling

> How errors are handled in this project.

---

## Overview

This project uses **defensive error handling** with result objects rather than throwing exceptions. Errors are captured, logged, and returned as part of the execution result.

---

## Error Types

### Result Objects (Preferred Pattern)

Instead of throwing exceptions, return result objects:

```java
// ToolExecuteResult - for tool execution
public class ToolExecuteResult {
    private final String output;
    private final boolean success;
    private final String error;
    
    public static ToolExecuteResult success(String output) { ... }
    public static ToolExecuteResult error(String error) { ... }
}

// AgentExecResult - for agent execution
public class AgentExecResult {
    private final String result;
    private final AgentState state;  // FINISHED, ERROR, INTERRUPTED, BLOCKED
}
```

**Location**: `light-ai-agent/src/main/java/cn/lightr/ai/agent/tool/`

### State-Based Error Handling

Agent errors are represented as states:

```java
public enum AgentState {
    IDLE,
    RUNNING,
    FINISHED,
    ERROR,       // Execution failed
    INTERRUPTED, // User interrupted
    BLOCKED      // Waiting for input
}
```

---

## Error Handling Patterns

### 1. Try-Catch with Logging

```java
// Example from BaseAgent
protected AgentExecResult handleExceptionWithSystemErrorReport(Throwable exception, List<AgentExecResult> results) {
    log.error("Agent {} execution failed with exception", name, exception);
    
    try {
        SystemErrorReportTool errorTool = new SystemErrorReportTool(currentPlanId, objectMapper);
        // Create structured error report
        String errorMessage = String.format("System execution error at step %d: %s",
            currentStep, exception.getMessage());
        // ...
    } catch (Exception e) {
        log.error("Failed to handle exception with SystemErrorReportTool", e);
        // Fallback error result
        return new AgentExecResult(fallbackError, AgentState.ERROR);
    }
}
```

**File**: `light-ai-agent/src/main/java/cn/lightr/ai/agent/core/BaseAgent.java:274-314`

### 2. Exceptionally for CompletableFuture

```java
// Example from BaseAgent
public CompletableFuture<AgentExecResult> run() {
    return runStepRecursive(1, results)
        .exceptionally(e -> handleExceptionWithSystemErrorReport(e, results))
        .thenApply(finalResult -> {
            state = finalResult.getState();
            return finalResult;
        });
}
```

**File**: `light-ai-agent/src/main/java/cn/lightr/ai/agent/core/BaseAgent.java:159-171`

### 3. Graceful Tool Error Handling

```java
// Example from ParallelExecutionService
public ToolExecuteResult executeSingleTool(...) {
    try {
        // Execute tool
        ToolExecuteResult result = ((ToolCallBiFunctionDef<Object>) tool).apply(input, context);
        return result;
    } catch (Exception e) {
        log.error("Error executing tool: {}", toolName, e);
        return ToolExecuteResult.error(e.getMessage());
    }
}
```

**File**: `light-ai-agent/src/main/java/cn/lightr/ai/agent/service/ParallelExecutionService.java:132-178`

---

## API Error Responses

### Tool Execution Errors

```java
// MCP tool error
return ToolExecuteResult.error("MCP tool error: " + e.getMessage());

// Tool not found
return ToolExecuteResult.error("Tool not found: " + toolName);
```

### Agent Execution Errors

```java
// Agent error result
return new AgentExecResult(errorOutput, AgentState.ERROR);
```

---

## Common Mistakes

### Avoid
- **Throwing exceptions without logging** - Always log before returning error
- **Silent failures** - Always return meaningful error messages
- **Catching generic Exception without rethrowing** - Be specific about error types

### Prefer
- **Result objects over exceptions** - `ToolExecuteResult.error()` instead of throwing
- **Structured error reports** - Use `SystemErrorReportTool` for agent errors
- **Defensive null checks** - Validate inputs before processing

---

## Error Logging Pattern

```java
// Standard error logging
log.error("Operation failed with exception", exception);

// With context
log.error("Agent {} execution failed at step {}", name, currentStep, exception);

// Debug level for recoverable errors
log.warn("Failed to parse tool input: {}", arguments, e);
```
