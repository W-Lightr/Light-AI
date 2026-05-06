# Logging Guidelines

> How logging is done in this project.

---

## Overview

This project uses **SLF4J** with **Lombok's @Slf4j annotation** for logging. Spring Boot's default logging configuration applies.

---

## Log Levels

| Level | When to Use | Example |
|-------|-------------|---------|
| `ERROR` | Failures that affect operation | Agent execution failure, tool errors |
| `WARN` | Recoverable issues, deprecated usage | Failed to parse input, fallback used |
| `INFO` | Important lifecycle events | Agent started, step completed, execution finished |
| `DEBUG` | Detailed operation info | Tool execution details, configuration init |

---

## Usage Patterns

### 1. Using @Slf4j Annotation (Preferred)

```java
@Slf4j
public class ParallelExecutionService {
    
    public void executeTool(String toolName) {
        log.debug("Executing tool: {}", toolName);
        // ...
        log.info("Tool {} executed successfully", toolName);
    }
}
```

**File**: `light-ai-agent/src/main/java/cn/lightr/ai/agent/service/ParallelExecutionService.java`

### 2. Static Logger (Alternative)

```java
public abstract class BaseAgent implements Agent {
    private static final Logger log = LoggerFactory.getLogger(BaseAgent.class);
    
    protected void handleError(Throwable e) {
        log.error("Agent {} execution failed", name, e);
    }
}
```

**File**: `light-ai-agent/src/main/java/cn/lightr/ai/agent/core/BaseAgent.java:41`

---

## What to Log

### Always Log
- **Agent lifecycle**: Start, step progress, completion, state changes
- **Tool execution**: Tool name, success/failure
- **Configuration**: Initialization of important beans
- **Errors**: All exceptions with stack trace

### Example Log Messages

```java
// Lifecycle
log.info("Agent {} execution completed with state: {}", name, state);
log.info("Agent {} executing step {}/{}", name, currentStep, properties.getMaxSteps());

// Tool execution
log.debug("Executing tool: {} with arguments: {}", toolName, arguments);
log.info("MCP tool {} executed successfully", toolName);

// Configuration
log.debug("Initializing ProviderRegistry");
log.debug("Initializing LightAIClient");

// Errors
log.error("Agent {} execution failed with exception", name, exception);
log.error("Error executing tool: {}", toolName, e);
```

---

## What NOT to Log

### Never Log
- **API keys** or tokens
- **User prompts** containing sensitive data
- **Conversation content** with PII
- **Internal state** on every operation (use DEBUG level)

### Be Careful With
- **Tool arguments** - May contain user data (use DEBUG level)
- **AI responses** - May contain sensitive info
- **Exception messages** - May expose internals (sanitize if needed)

---

## Structured Logging

### Pattern: Context in Log Message

```java
// Good: Include context
log.info("Agent {} terminating with summary", name);
log.error("Failed to handle exception with SystemErrorReportTool", e);

// Good: Parameterized (not string concatenation)
log.debug("Initializing DynamicProviderManager with {} config sources", configSources.size());

// Avoid: String concatenation
log.info("Agent " + name + " started");  // Don't do this
```

---

## Common Patterns

### Auto-Configuration Logging

```java
@Bean
@ConditionalOnMissingBean
public ProviderRegistry providerRegistry() {
    log.debug("Initializing ProviderRegistry");
    return new ProviderRegistry();
}
```

**File**: `light-ai-core/src/main/java/cn/lightr/ai/core/autoconfigure/LightAiAutoConfiguration.java:48-53`

### Error with Context

```java
log.error("Agent {} execution failed at step {}", name, currentStep, exception);
```

### Conditional Debug Logging

```java
if (log.isDebugEnabled()) {
    log.debug("Detailed info: {}", expensiveOperation());
}
```
