# Quality Guidelines

> Code quality standards for backend development.

---

## Overview

This project follows **Spring Boot conventions** with additional quality standards for AI integration code. Code should be clean, well-documented, and follow the established patterns.

---

## Forbidden Patterns

### 1. Never Do This

```java
// ❌ Don't: Catch and swallow exceptions
try {
    doSomething();
} catch (Exception e) {
    // ignored
}

// ❌ Don't: Use raw types
List list = new ArrayList();  // Use List<Type>

// ❌ Don't: String concatenation in logs
log.info("Agent " + name + " started");

// ❌ Don't: Expose internal state without validation
public String getApiKey() { return apiKey; }  // Sensitive data

// ❌ Don't: Hardcode values
private static final int MAX_STEPS = 100;  // Use properties
```

### 2. Avoid These Patterns

```java
// ⚠️ Avoid: Mutable static state
private static List<Agent> agents = new ArrayList<>();  // Prefer instance state

// ⚠️ Avoid: Deeply nested conditionals
if (a) { if (b) { if (c) { } } }  // Extract methods or use early returns

// ⚠️ Avoid: God classes with >500 lines
// Split into focused components
```

---

## Required Patterns

### 1. Apache License Header (All Files)

```java
/*
 * Copyright 2025 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
```

### 2. Class Javadoc with @author

```java
/**
 * AI engine abstraction interface
 * All AI engines (Spring AI, Custom, etc.) must implement this interface
 *
 * @author Lightr
 */
public interface AIEngine {
```

**File**: `light-ai-core/src/main/java/cn/lightr/ai/core/engine/AIEngine.java`

### 3. Interface for Abstractions

```java
// Define interface
public interface Agent {
    String getId();
    String getName();
    AgentState getState();
}

// Provide abstract base implementation
public abstract class BaseAgent implements Agent {
    // Common functionality
}

// Concrete implementations
public class ReActAgent extends BaseAgent { }
public class DynamicAgent extends BaseAgent { }
```

### 4. Spring Boot Auto-Configuration Pattern

```java
@Slf4j
@AutoConfiguration
@ConditionalOnClass(LightAIClient.class)
@ConditionalOnProperty(name = "lightr.ai.enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(LightAiProperties.class)
public class LightAiAutoConfiguration {
    
    @Bean
    @ConditionalOnMissingBean
    public LightAIClient lightAIClient(...) {
        log.debug("Initializing LightAIClient");
        return new LightAIClient(...);
    }
}
```

**File**: `light-ai-core/src/main/java/cn/lightr/ai/core/autoconfigure/LightAiAutoConfiguration.java`

---

## Testing Requirements

### Current State
This project currently has **no test files**. When tests are added:

### Test Naming Convention
```java
class AgentTest {
    @Test
    void should_returnAgentId_when_getIdCalled() { }
    
    @Test
    void should_throwException_when_inputIsNull() { }
}
```

### Test Structure (AAA Pattern)
```java
@Test
void should_executeTool_when_toolExists() {
    // Arrange
    ToolCallBackContext context = new ToolCallBackContext(...);
    
    // Act
    ToolExecuteResult result = service.executeSingleTool(toolCall, contextMap, null, toolContext);
    
    // Assert
    assertThat(result.isSuccess()).isTrue();
}
```

---

## Code Review Checklist

### Before Submitting PR

- [ ] Apache License header present on all new files
- [ ] Javadoc on public classes and methods
- [ ] `@author Lightr` in class Javadoc
- [ ] No hardcoded sensitive values (API keys, passwords)
- [ ] SLF4J logging used (not System.out.println)
- [ ] Error handling returns result objects, not thrown exceptions
- [ ] Configuration uses `*Properties` classes with `@ConfigurationProperties`
- [ ] Auto-configuration uses `@ConditionalOnMissingBean` for extensibility

### Review Focus Areas

1. **Interface Design**: Is the abstraction clean and focused?
2. **Error Handling**: Are errors logged and returned appropriately?
3. **Thread Safety**: Are shared resources using ConcurrentHashMap or synchronization?
4. **Memory**: Are resources cleaned up in finally blocks or shutdown methods?
5. **Configuration**: Can users override beans for customization?

---

## Code Style

### Imports
```java
// Java standard library first
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

// Third-party libraries second
import org.springframework.ai.chat.messages.Message;
import com.fasterxml.jackson.databind.ObjectMapper;

// Project imports last
import cn.lightr.ai.core.engine.AIEngine;
```

### Formatting
- **Indentation**: 4 spaces (no tabs)
- **Line length**: 120 characters max
- **Braces**: K&R style (opening brace on same line)

### Lombok Usage
```java
@Slf4j           // For logging
@Getter          // For getters
@Setter          // For setters
@Builder         // For builder pattern
@AllArgsConstructor  // For all-args constructor
@NoArgsConstructor   // For no-args constructor
```
