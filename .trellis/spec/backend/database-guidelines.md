# Database Guidelines

> Database patterns and conventions for this project.

---

## Overview

This project is an **AI integration library** (not a traditional CRUD application). It primarily uses **in-memory storage** for session management and execution recording. There is no traditional database layer.

---

## Storage Patterns

### In-Memory Storage
For session/recording data, the project uses in-memory maps:

```java
// Example: InMemoryPlanExecutionRecorder
@Service
public class InMemoryPlanExecutionRecorder implements PlanExecutionRecorder {
    private final Map<String, PlanExecutionRecord> records = new ConcurrentHashMap<>();
    
    @Override
    public void save(PlanExecutionRecord record) {
        records.put(record.getPlanId(), record);
    }
}
```

**Location**: `light-ai-agent/src/main/java/cn/lightr/ai/agent/recorder/service/`

### Session Memory
Session memory records are stored in memory with LLM-based extraction:

```java
// SessionMemoryRecord - stores conversation summaries
public class SessionMemoryRecord {
    private String sessionId;
    private List<SessionMemorySection> sections;
}
```

---

## Configuration Storage

Configuration is loaded from:
- `application.yml` / `application.yaml` (via `YamlConfigSource`)
- JSON files (via `JsonConfigSource`)

```java
// Example configuration loading
@Bean
public YamlConfigSource yamlConfigSource(LightAiProperties properties) {
    return new YamlConfigSource(properties);
}
```

---

## Naming Conventions

| Type | Convention | Example |
|------|------------|---------|
| Record classes | `*Record` | `AgentExecutionRecord`, `SessionMemoryRecord` |
| Storage maps | `Map<String, Type>` | `Map<String, PlanExecutionRecord>` |
| Service interfaces | `*Recorder`, `*Service` | `PlanExecutionRecorder` |

---

## Common Mistakes

### Avoid
- **Adding database dependencies** - This is a library, not an application
- **Persistent storage for execution records** - Use in-memory by default
- **JPA/Hibernate** - Not needed for this project

### Prefer
- **ConcurrentHashMap** for thread-safe in-memory storage
- **Repository pattern** if future database support is needed
- **Interface abstraction** (`PlanExecutionRecorder`) for flexibility

---

## Extension Points

If database persistence is needed in the future:
1. Create interface implementation (e.g., `JpaPlanExecutionRecorder`)
2. Use `@ConditionalOnMissingBean` for auto-configuration
3. Add to `light-ai-dependencies` for version management
