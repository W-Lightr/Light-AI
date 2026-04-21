# Session Memory 完整代码解析

> 本文档逐行解释 `light-ai-agent/src/main/java/cn/lightr/ai/agent/session` 目录下的所有代码及其关联关系。

---

## 目录结构

```
session/
├── config/
│   ├── SessionMemoryProperties.java      # 配置属性
│   └── SessionMemoryAutoConfiguration.java # 自动配置
├── extractor/
│   ├── SessionMemoryExtractor.java       # 提取器接口
│   └── DefaultSessionMemoryExtractor.java # 默认提取器实现
├── model/
│   ├── SessionMemoryRecord.java          # Session Memory 记录
│   └── SessionMemorySection.java         # Section 数据模型
├── service/
│   ├── SessionMemoryService.java         # 服务接口
│   └── DefaultSessionMemoryService.java  # 默认服务实现
└── storage/
    ├── SessionMemoryStorage.java         # Session Memory 存储接口
    ├── InMemorySessionMemoryStorage.java # 内存存储实现
    └── ConversationHistoryStorage.java   # 对话历史存储
```

---

## 一、数据模型层 (model)

### 1.1 SessionMemorySection.java

**作用**：定义单个 Section（章节）的数据结构，用于存储任务执行的某个方面的信息。

```java
package cn.lightr.ai.agent.session.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Session Memory 单个 Section
 *
 * @author Lightr
 */
@Data                          // Lombok：自动生成 getter/setter/toString/equals/hashCode
@Builder                       // Lombok：生成 builder 模式
@NoArgsConstructor              // Lombok：生成无参构造函数
@AllArgsConstructor             // Lombok：生成全参构造函数
public class SessionMemorySection {

    /**
     * Section 名称
     * 如：current_state、files、errors 等
     */
    private String name;

    /**
     * Markdown 内容
     * Section 的实际内容，以 Markdown 格式存储
     */
    private String content;

    /**
     * 估算 Token 数量
     * 用于控制注入 LLM 时的内容长度
     */
    private int estimatedTokens;

    /**
     * 最后更新时间
     * 记录 Section 最后修改的时间
     */
    private LocalDateTime lastUpdated;

    /**
     * 默认 Section 名称常量
     * 定义 6 个标准 Section，对应 Claude Code 的 Session Memory 结构
     */
    public static final String CURRENT_STATE = "current_state";  // 当前状态：正在做什么、下一步
    public static final String FILES = "files";                   // 文件：涉及的文件及说明
    public static final String ERRORS = "errors";                 // 错误：遇到的错误及修复方法
    public static final String WORKLOG = "worklog";               // 日志：步骤操作记录
    public static final String DECISIONS = "decisions";          // 决策：关键决策和推理
    public static final String KEY_RESULTS = "key_results";      // 结果：重要输出结果

    /**
     * 计算 Token 数量（简单估算：4字符/token）
     * 这是一个粗略估算，实际 Token 数量可能不同
     * 
     * @return 估算的 Token 数量
     */
    public int calculateTokens() {
        if (content == null || content.isEmpty()) {
            return 0;           // 空内容返回 0
        }
        return content.length() / 4;  // 按 4 字符 = 1 Token 估算
    }
}
```

**关键点**：
- 使用常量定义 6 个标准 Section 名称，确保全局一致性
- Token 估算使用简单的字符长度除 4，不精确但足够用于控制注入长度

---

### 1.2 SessionMemoryRecord.java

**作用**：定义完整的 Session Memory 记录，包含多个 Section 和元数据。

```java
package cn.lightr.ai.agent.session.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

/**
 * Session Memory 记录
 * 结构化存储 Agent 任务执行状态
 *
 * @author Lightr
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SessionMemoryRecord {

    /**
     * Session ID
     * 唯一标识一个会话，用于关联多次请求
     */
    private String sessionId;

    /**
     * 关联的 Plan ID
     * 关联到 Agent 执行的根计划 ID
     */
    private String rootPlanId;

    /**
     * 用户原始请求
     * 保存用户的原始请求内容，用于上下文理解
     */
    private String userRequest;

    /**
     * 各 Section 内容
     * 使用 Map 存储，key 是 Section 名称，value 是 SessionMemorySection 对象
     * @Builder.Default：Builder 模式下默认初始化为空 HashMap
     */
    @Builder.Default
    private Map<String, SessionMemorySection> sections = new HashMap<>();

    /**
     * 估算总 Token 数量
     * 所有 Section 的 Token 总和
     */
    private int estimatedTokens;

    /**
     * 创建时间
     * Session Memory 创建的时间
     */
    private LocalDateTime createdAt;

    /**
     * 最后更新时间
     * Session Memory 最后修改的时间
     */
    private LocalDateTime updatedAt;

    /**
     * 最后提取时间
     * 记录最后一次从执行记录提取状态的时间
     */
    private LocalDateTime lastExtractionTime;

    /**
     * 获取或创建 Section
     * 如果 Section 不存在，则创建一个新的空 Section
     * 
     * @param name Section 名称
     * @return SessionMemorySection 对象
     */
    public SessionMemorySection getSection(String name) {
        // computeIfAbsent：如果 key 不存在，则计算并添加
        return sections.computeIfAbsent(name, k -> SessionMemorySection.builder()
            .name(k)                       // 设置 Section 名称
            .content("")                   // 初始化为空内容
            .lastUpdated(LocalDateTime.now())  // 设置当前时间
            .build());
    }

    /**
     * 更新 Section 内容
     * 更新指定 Section 的内容和相关时间戳
     * 
     * @param name Section 名称
     * @param content 新内容
     */
    public void updateSection(String name, String content) {
        SessionMemorySection section = getSection(name);  // 获取或创建 Section
        section.setContent(content);                      // 设置内容
        section.setLastUpdated(LocalDateTime.now());     // 更新时间
        section.setEstimatedTokens(section.calculateTokens());  // 重算 Token
        this.updatedAt = LocalDateTime.now();             // 更新记录的整体更新时间
        recalculateTotalTokens();                         // 重算总 Token
    }

    /**
     * 重新计算总 Token 数量
     * 遍历所有 Section，累加 Token 数量
     */
    public void recalculateTotalTokens() {
        int total = 0;
        for (SessionMemorySection section : sections.values()) {
            total += section.getEstimatedTokens();  // 累加每个 Section 的 Token
        }
        this.estimatedTokens = total;               // 更新总 Token
    }

    /**
     * 转换为 Markdown 格式
     * 生成完整的 Markdown 文档，用于存储或展示
     * 
     * @return Markdown 字符串
     */
    public String toMarkdown() {
        StringBuilder sb = new StringBuilder();

        // 添加标题：Session ID
        sb.append("# Session: ").append(sessionId).append("\n\n");

        // 添加用户请求
        if (userRequest != null && !userRequest.isEmpty()) {
            sb.append("## User Request\n");
            sb.append(userRequest).append("\n\n");
        }

        // 添加各 Section（按固定顺序）
        // 每个调用 appendSectionMarkdown 方法添加一个 Section
        appendSectionMarkdown(sb, SessionMemorySection.CURRENT_STATE, "Current State", "当前正在做什么、下一步行动");
        appendSectionMarkdown(sb, SessionMemorySection.FILES, "Files", "涉及的文件及说明");
        appendSectionMarkdown(sb, SessionMemorySection.ERRORS, "Errors", "遇到的错误及修复方法");
        appendSectionMarkdown(sb, SessionMemorySection.WORKLOG, "Worklog", "步骤日志");
        appendSectionMarkdown(sb, SessionMemorySection.DECISIONS, "Decisions", "关键决策");
        appendSectionMarkdown(sb, SessionMemorySection.KEY_RESULTS, "Key Results", "重要输出结果");

        return sb.toString();
    }

    /**
     * 辅助方法：添加单个 Section 的 Markdown
     * 
     * @param sb StringBuilder
     * @param sectionKey Section 常量名称
     * @param title 显示标题
     * @param description 描述文字
     */
    private void appendSectionMarkdown(StringBuilder sb, String sectionKey, String title, String description) {
        SessionMemorySection section = sections.get(sectionKey);  // 获取 Section
        sb.append("## ").append(title).append("\n");              // 添加标题
        sb.append("_").append(description).append("_\n");         // 添加斜体描述
        if (section != null && section.getContent() != null && !section.getContent().isEmpty()) {
            sb.append(section.getContent()).append("\n");         // 添加内容（如果有）
        }
        sb.append("\n");                                           // 添加空行分隔
    }

    /**
     * 获取摘要格式（用于注入 LLM）
     * 只包含有内容的 Section，格式更简洁，适合注入到 LLM 请求中
     * 
     * @return 摘要 Markdown 字符串
     */
    public String toSummaryMarkdown() {
        StringBuilder sb = new StringBuilder();

        // 只包含有内容的 Section（不包括 DECISIONS）
        for (String key : new String[]{
            SessionMemorySection.CURRENT_STATE,
            SessionMemorySection.FILES,
            SessionMemorySection.ERRORS,
            SessionMemorySection.WORKLOG,
            SessionMemorySection.KEY_RESULTS
        }) {
            SessionMemorySection section = sections.get(key);
            // 只有非空内容才添加
            if (section != null && section.getContent() != null && !section.getContent().isEmpty()) {
                sb.append("# ").append(key.replace("_", " ").toUpperCase()).append("\n");  // 标题（大写）
                sb.append(section.getContent()).append("\n\n");                            // 内容
            }
        }

        return sb.toString();
    }
}
```

**关键点**：
- `sections` 使用 Map 结构，灵活支持自定义 Section
- `toSummaryMarkdown()` 专门用于注入 LLM，内容更精简
- `updateSection()` 自动更新时间戳和 Token 计数

---

## 二、存储层 (storage)

### 2.1 SessionMemoryStorage.java

**作用**：定义 Session Memory 存储接口，支持多种存储实现。

```java
package cn.lightr.ai.agent.session.storage;

import cn.lightr.ai.agent.session.model.SessionMemoryRecord;
import reactor.core.publisher.Mono;

/**
 * Session Memory 存储接口
 *
 * @author Lightr
 */
public interface SessionMemoryStorage {

    /**
     * 保存 Session Memory
     * 
     * @param sessionId Session ID
     * @param record Session Memory 记录
     * @return Mono<Void> 异步返回
     */
    Mono<Void> save(String sessionId, SessionMemoryRecord record);

    /**
     * 获取 Session Memory
     * 
     * @param sessionId Session ID
     * @return Mono<SessionMemoryRecord> 异步返回记录
     */
    Mono<SessionMemoryRecord> get(String sessionId);

    /**
     * 获取 Markdown 格式
     * 直接返回 Markdown 字符串，方便展示或存储
     * 
     * @param sessionId Session ID
     * @return Mono<String> Markdown 字符串
     */
    Mono<String> getMarkdown(String sessionId);

    /**
     * 更新单个 Section
     * 只更新某个 Section，不重写整个记录
     * 
     * @param sessionId Session ID
     * @param sectionName Section 名称
     * @param content Section 内容
     * @return Mono<Void>
     */
    Mono<Void> updateSection(String sessionId, String sectionName, String content);

    /**
     * 清除 Session Memory
     * 删除指定 Session 的所有记录
     * 
     * @param sessionId Session ID
     * @return Mono<Void>
     */
    Mono<Void> clear(String sessionId);

    /**
     * 检查是否存在
     * 
     * @param sessionId Session ID
     * @return Mono<Boolean>
     */
    Mono<Boolean> exists(String sessionId);
}
```

**关键点**：
- 所有方法返回 `Mono`，支持异步非阻塞操作
- 设计为接口，便于扩展 FILE、Redis 等存储实现

---

### 2.2 InMemorySessionMemoryStorage.java

**作用**：内存存储实现，使用 ConcurrentHashMap 存储。

```java
package cn.lightr.ai.agent.session.storage;

import cn.lightr.ai.agent.session.model.SessionMemoryRecord;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.concurrent.ConcurrentHashMap;

/**
 * 内存存储实现
 * 使用 ConcurrentHashMap 存储 Session Memory
 *
 * @author Lightr
 */
@Slf4j                           // Lombok：自动生成 log 日志对象
public class InMemorySessionMemoryStorage implements SessionMemoryStorage {

    /**
     * 存储容器
     * ConcurrentHashMap：线程安全的高并发 Map
     * Key: sessionId, Value: SessionMemoryRecord
     */
    private final ConcurrentHashMap<String, SessionMemoryRecord> storage = new ConcurrentHashMap<>();

    /**
     * 保存 Session Memory
     */
    @Override
    public Mono<Void> save(String sessionId, SessionMemoryRecord record) {
        return Mono.fromRunnable(() -> {
            // fromRunnable：将 Runnable 转换为 Mono
            storage.put(sessionId, record);  // 存入 Map（覆盖旧值）
            log.debug("Saved session memory for sessionId: {}, tokens: {}",
                sessionId, record.getEstimatedTokens());
        })
        .subscribeOn(Schedulers.boundedElastic())  // 在弹性线程池执行，避免阻塞
        .then();                                    // 转换为 Mono<Void>
    }

    /**
     * 获取 Session Memory
     */
    @Override
    public Mono<SessionMemoryRecord> get(String sessionId) {
        return Mono.fromCallable(() -> {
            // fromCallable：将 Callable 转换为 Mono
            SessionMemoryRecord record = storage.get(sessionId);  // 从 Map 获取
            log.debug("Retrieved session memory for sessionId: {}, exists: {}",
                sessionId, record != null);
            return record;  // 返回记录（可能为 null）
        })
        .subscribeOn(Schedulers.boundedElastic());  // 在弹性线程池执行
    }

    /**
     * 获取 Markdown 格式
     */
    @Override
    public Mono<String> getMarkdown(String sessionId) {
        return get(sessionId)  // 先获取记录
            .map(record -> record != null ? record.toMarkdown() : "");  // 转换为 Markdown
    }

    /**
     * 更新单个 Section
     */
    @Override
    public Mono<Void> updateSection(String sessionId, String sectionName, String content) {
        return Mono.fromRunnable(() -> {
            SessionMemoryRecord record = storage.get(sessionId);  // 获取记录
            if (record != null) {
                record.updateSection(sectionName, content);  // 更新 Section
                log.debug("Updated section '{}' for sessionId: {}", sectionName, sessionId);
            } else {
                log.warn("Session not found for sessionId: {}", sessionId);  // 未找到警告
            }
        })
        .subscribeOn(Schedulers.boundedElastic())
        .then();
    }

    /**
     * 清除 Session Memory
     */
    @Override
    public Mono<Void> clear(String sessionId) {
        return Mono.fromRunnable(() -> {
            storage.remove(sessionId);  // 从 Map 移除
            log.debug("Cleared session memory for sessionId: {}", sessionId);
        })
        .subscribeOn(Schedulers.boundedElastic())
        .then();
    }

    /**
     * 检查是否存在
     */
    @Override
    public Mono<Boolean> exists(String sessionId) {
        return Mono.fromCallable(() -> storage.containsKey(sessionId))  // 检查 key 是否存在
            .subscribeOn(Schedulers.boundedElastic());
    }

    /**
     * 获取所有 Session ID
     * 扩展方法：不在接口中定义
     */
    public Mono<java.util.List<String>> getAllSessionIds() {
        return Mono.fromCallable(() -> 
            (java.util.List<String>) new java.util.ArrayList<>(storage.keySet()))  // 返回所有 key
            .subscribeOn(Schedulers.boundedElastic());
    }

    /**
     * 获取存储大小
     * 返回当前存储的 Session 数量
     */
    public int size() {
        return storage.size();
    }

    /**
     * 清空所有存储
     */
    public void clearAll() {
        storage.clear();  // 清空整个 Map
        log.info("Cleared all session memory storage");
    }
}
```

**关键点**：
- `ConcurrentHashMap` 保证线程安全
- `Schedulers.boundedElastic()` 适合 I/O 密集型操作
- 应用重启后数据丢失，适合测试或短期会话

---

### 2.3 ConversationHistoryStorage.java

**作用**：存储对话历史（完整的消息链），与 Session Memory 不同，这里存储原始 Message 对象。

```java
package cn.lightr.ai.agent.session.storage;

import cn.lightr.ai.agent.session.config.SessionMemoryProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.Message;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Conversation History Storage
 * Automatically saves and loads conversation history across multiple requests
 *
 * @author Lightr
 */
@Slf4j
public class ConversationHistoryStorage {

    /**
     * 存储容器
     * Key: sessionId, Value: List<Message>（消息链）
     * Message 是 Spring AI 的消息对象，包含 role 和 content
     */
    private final ConcurrentHashMap<String, List<Message>> historyStorage = new ConcurrentHashMap<>();

    /**
     * 保存对话历史
     * 
     * @param sessionId Session ID
     * @param messages 消息列表
     * @return Mono<Void>
     */
    public Mono<Void> save(String sessionId, List<Message> messages) {
        return Mono.fromRunnable(() -> {
            // 创建副本，避免外部修改影响存储
            List<Message> copy = new ArrayList<>(messages);
            historyStorage.put(sessionId, copy);  // 存入（覆盖旧值）
            log.info("Saved conversation history for sessionId: {} ({} messages)",
                sessionId, messages.size());
        })
        .subscribeOn(Schedulers.boundedElastic())
        .then();
    }

    /**
     * 获取对话历史
     * 
     * @param sessionId Session ID
     * @return Mono<List<Message>>
     */
    public Mono<List<Message>> get(String sessionId) {
        return Mono.fromCallable(() -> {
            List<Message> history = historyStorage.get(sessionId);  // 获取
            if (history != null) {
                log.info("Loaded conversation history for sessionId: {} ({} messages)",
                    sessionId, history.size());
                // 返回副本，避免外部修改影响存储
                return (List<Message>) new ArrayList<>(history);
            }
            log.debug("No conversation history found for sessionId: {}", sessionId);
            return new ArrayList<Message>();  // 返回空列表
        })
        .subscribeOn(Schedulers.boundedElastic());
    }

    /**
     * 检查是否存在历史
     */
    public boolean exists(String sessionId) {
        return historyStorage.containsKey(sessionId);
    }

    /**
     * 清除对话历史
     */
    public Mono<Void> clear(String sessionId) {
        return Mono.fromRunnable(() -> {
            historyStorage.remove(sessionId);  // 移除
            log.info("Cleared conversation history for sessionId: {}", sessionId);
        })
        .subscribeOn(Schedulers.boundedElastic())
        .then();
    }

    /**
     * 获取存储大小
     */
    public int size() {
        return historyStorage.size();
    }

    /**
     * 清空所有存储
     */
    public void clearAll() {
        historyStorage.clear();
        log.info("Cleared all conversation history storage");
    }
}
```

**关键点**：
- 与 `SessionMemoryStorage` 不同，这里存储原始 Message 对象（Spring AI 类型）
- 消息链格式：`[user, assistant, user(tool_result), assistant, ...]`
- 用于跨请求保持对话上下文

---

## 三、提取器层 (extractor)

### 3.1 SessionMemoryExtractor.java

**作用**：定义从执行记录提取 Session Memory 的接口。

```java
package cn.lightr.ai.agent.session.extractor;

import cn.lightr.ai.agent.recorder.entity.AgentExecutionRecord;
import cn.lightr.ai.agent.recorder.entity.ThinkActRecord;
import cn.lightr.ai.agent.session.model.SessionMemoryRecord;

import java.util.List;

/**
 * Session Memory 提取器接口
 * 从执行记录中提取结构化状态信息
 *
 * @author Lightr
 */
public interface SessionMemoryExtractor {

    /**
     * 提取当前状态
     * 包含：正在做什么、下一步行动
     * 
     * @param agent Agent 执行记录
     * @return Markdown 内容
     */
    String extractCurrentState(AgentExecutionRecord agent);

    /**
     * 提取文件信息
     * 包含：创建/修改/读取的文件及说明
     * 
     * @param records ThinkAct 记录列表
     * @return Markdown 内容
     */
    String extractFiles(List<ThinkActRecord> records);

    /**
     * 提取错误信息
     * 包含：遇到的错误及修复方法
     * 
     * @param records ThinkAct 记录列表
     * @return Markdown 内容
     */
    String extractErrors(List<ThinkActRecord> records);

    /**
     * 提取工作日志
     * 包含：按步骤的操作记录
     * 
     * @param records ThinkAct 记录列表
     * @return Markdown 内容
     */
    String extractWorklog(List<ThinkActRecord> records);

    /**
     * 提取决策信息
     * 包含：关键决策和推理过程
     * 
     * @param records ThinkAct 记录列表
     * @return Markdown 内容
     */
    String extractDecisions(List<ThinkActRecord> records);

    /**
     * 提取关键结果
     * 包含：重要的输出结果
     * 
     * @param records ThinkAct 记录列表
     * @return Markdown 内容
     */
    String extractKeyResults(List<ThinkActRecord> records);

    /**
     * 构建完整的 Session Memory 记录
     * 调用上述各方法，组装完整记录
     * 
     * @param sessionId Session ID
     * @param userRequest 用户请求
     * @param agent Agent 执行记录
     * @return SessionMemoryRecord
     */
    SessionMemoryRecord build(String sessionId, String userRequest, AgentExecutionRecord agent);

    /**
     * 压缩 Section 内容
     * 当内容过长时，截断到目标 Token 数
     * 
     * @param content 原始内容
     * @param targetTokens 目标 Token 数
     * @return 压缩后的内容
     */
    String compressSection(String content, int targetTokens);
}
```

**关键点**：
- 输入是 `AgentExecutionRecord` 和 `ThinkActRecord`（来自 recorder 模块）
- 输出是 Markdown 字符串和 `SessionMemoryRecord`

---

### 3.2 DefaultSessionMemoryExtractor.java

**作用**：默认提取器实现，从执行记录提取结构化信息。

```java
package cn.lightr.ai.agent.session.extractor;

import cn.lightr.ai.agent.recorder.entity.ActToolInfo;
import cn.lightr.ai.agent.recorder.entity.AgentExecutionRecord;
import cn.lightr.ai.agent.recorder.entity.ThinkActRecord;
import cn.lightr.ai.agent.session.model.SessionMemoryRecord;
import cn.lightr.ai.agent.session.model.SessionMemorySection;
import lombok.extern.slf4j.Slf4j;

import java.time.LocalDateTime;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 默认 Session Memory 提取器实现
 * 从 Agent 执行记录中提取结构化状态
 *
 * @author Lightr
 */
@Slf4j
public class DefaultSessionMemoryExtractor implements SessionMemoryExtractor {

    /**
     * 文件操作工具名称集合
     * 用于识别哪些工具是文件操作，从而提取文件信息
     */
    private static final Set<String> FILE_TOOL_NAMES = Set.of(
        "fs-write_file", "fs-read_file", "fs-list_directory",
        "write_file", "read_file", "file_write", "file_read"
    );

    /**
     * 文件路径提取正则表达式
     * 用于从 JSON 参数中提取 file_path 或 path 字段值
     */
    private static final Pattern FILE_PATH_PATTERN = Pattern.compile(
        "(file_path|path|filepath)[\"']?\\s*[:=]\\s*[\"']([^\"']+)[\"']",
        Pattern.CASE_INSENSITIVE  // 大小写不敏感
    );

    /**
     * 提取当前状态
     */
    @Override
    public String extractCurrentState(AgentExecutionRecord agent) {
        if (agent == null) {
            return "";  // 空记录返回空字符串
        }

        StringBuilder sb = new StringBuilder();

        // 1. 当前状态
        String status = agent.getStatus() != null ? agent.getStatus().toString() : "UNKNOWN";
        sb.append("状态: ").append(status).append("\n");

        // 2. Agent 名称和描述
        sb.append("Agent: ").append(agent.getAgentName()).append("\n");
        if (agent.getAgentDescription() != null) {
            sb.append("描述: ").append(agent.getAgentDescription()).append("\n");
        }

        // 3. 当前步骤（从 ThinkAct 记录获取）
        List<ThinkActRecord> steps = agent.getThinkActSteps();
        if (steps != null && !steps.isEmpty()) {
            ThinkActRecord lastStep = steps.get(steps.size() - 1);  // 获取最后一步
            sb.append("当前步骤: ").append(lastStep.getStepNumber()).append("\n");

            // 下一步行动（基于最后一步的工具调用）
            if (lastStep.getActToolInfoList() != null && !lastStep.getActToolInfoList().isEmpty()) {
                sb.append("最近操作:\n");
                for (ActToolInfo tool : lastStep.getActToolInfoList()) {
                    sb.append("- ").append(tool.getName()).append("\n");
                }
            }
        }

        // 4. 结果或错误
        if (agent.getResult() != null && !agent.getResult().isEmpty()) {
            sb.append("结果: ").append(truncate(agent.getResult(), 200)).append("\n");  // 截断到 200 字符
        }
        if (agent.getErrorMessage() != null && !agent.getErrorMessage().isEmpty()) {
            sb.append("错误: ").append(truncate(agent.getErrorMessage(), 200)).append("\n");
        }

        return sb.toString();
    }

    /**
     * 提取文件信息
     */
    @Override
    public String extractFiles(List<ThinkActRecord> records) {
        if (records == null || records.isEmpty()) {
            return "";
        }

        // 使用 LinkedHashMap 保持插入顺序
        Map<String, String> fileMap = new LinkedHashMap<>();

        for (ThinkActRecord record : records) {
            if (record.getActToolInfoList() == null) {
                continue;  // 无工具调用则跳过
            }

            for (ActToolInfo tool : record.getActToolInfoList()) {
                // 只处理文件操作工具
                if (FILE_TOOL_NAMES.contains(tool.getName())) {
                    // 从参数中提取文件路径
                    String filePath = extractFilePath(tool.getParameters());
                    if (filePath != null && !filePath.isEmpty()) {
                        String description = String.format("步骤 %d - %s",
                            record.getStepNumber(), tool.getName());
                        fileMap.put(filePath, description);  // 同一文件会覆盖，保留最新描述
                    }
                }
            }
        }

        if (fileMap.isEmpty()) {
            return "";  // 无文件操作
        }

        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> entry : fileMap.entrySet()) {
            sb.append("- ").append(entry.getKey()).append("\n");     // 文件路径
            sb.append("  ").append(entry.getValue()).append("\n");   // 描述
        }

        return sb.toString();
    }

    /**
     * 提取错误信息
     */
    @Override
    public String extractErrors(List<ThinkActRecord> records) {
        if (records == null || records.isEmpty()) {
            return "";
        }

        StringBuilder sb = new StringBuilder();
        List<String> errors = new ArrayList<>();

        for (ThinkActRecord record : records) {
            if (record.getActToolInfoList() == null) {
                continue;
            }

            for (ActToolInfo tool : record.getActToolInfoList()) {
                // 检查工具结果是否包含错误
                if (tool.getResult() != null && containsError(tool.getResult())) {
                    errors.add(String.format("步骤 %d - %s: %s",
                        record.getStepNumber(),
                        tool.getName(),
                        truncate(tool.getResult(), 150)));  // 截断到 150 字符
                }
            }
        }

        if (errors.isEmpty()) {
            return "无错误记录";  // 无错误时返回提示
        }

        for (String error : errors) {
            sb.append("- ").append(error).append("\n");
        }

        return sb.toString();
    }

    /**
     * 提取工作日志
     */
    @Override
    public String extractWorklog(List<ThinkActRecord> records) {
        if (records == null || records.isEmpty()) {
            return "";
        }

        StringBuilder sb = new StringBuilder();
        int stepCount = 0;

        for (ThinkActRecord record : records) {
            stepCount++;
            sb.append(stepCount).append(". ");

            // 思考输出（截断到 100 字符）
            if (record.getThinkOutput() != null && !record.getThinkOutput().isEmpty()) {
                sb.append("思考: ").append(truncate(record.getThinkOutput(), 100));
            }

            // 工具调用（列出所有工具名称）
            if (record.getActToolInfoList() != null && !record.getActToolInfoList().isEmpty()) {
                sb.append(" | 工具: ");
                for (int i = 0; i < record.getActToolInfoList().size(); i++) {
                    ActToolInfo tool = record.getActToolInfoList().get(i);
                    sb.append(tool.getName());
                    if (i < record.getActToolInfoList().size() - 1) {
                        sb.append(", ");  // 多个工具用逗号分隔
                    }
                }
            }

            // 结果状态（截断到 50 字符）
            if (record.getActionResult() != null) {
                sb.append(" | 结果: ").append(truncate(record.getActionResult(), 50));
            }

            sb.append("\n");
        }

        return sb.toString();
    }

    /**
     * 提取决策信息
     */
    @Override
    public String extractDecisions(List<ThinkActRecord> records) {
        if (records == null || records.isEmpty()) {
            return "";
        }

        StringBuilder sb = new StringBuilder();

        for (ThinkActRecord record : records) {
            // 从思考输出中提取决策（简单实现：直接截取思考内容）
            if (record.getThinkOutput() != null && !record.getThinkOutput().isEmpty()) {
                String decision = truncate(record.getThinkOutput(), 150);
                sb.append("步骤 ").append(record.getStepNumber()).append(": ")
                    .append(decision).append("\n");
            }
        }

        return sb.toString();
    }

    /**
     * 提取关键结果
     */
    @Override
    public String extractKeyResults(List<ThinkActRecord> records) {
        if (records == null || records.isEmpty()) {
            return "";
        }

        StringBuilder sb = new StringBuilder();

        for (ThinkActRecord record : records) {
            if (record.getActToolInfoList() == null) {
                continue;
            }

            for (ActToolInfo tool : record.getActToolInfoList()) {
                // 只收集成功的短结果（<200 字符）
                if (tool.getResult() != null && !containsError(tool.getResult())) {
                    if (tool.getResult().length() < 200) {
                        sb.append("- ").append(tool.getName()).append(": ")
                            .append(tool.getResult()).append("\n");
                    }
                }
            }
        }

        return sb.toString();
    }

    /**
     * 构建完整的 Session Memory 记录
     */
    @Override
    public SessionMemoryRecord build(String sessionId, String userRequest, AgentExecutionRecord agent) {
        // 1. 创建基础记录
        SessionMemoryRecord record = SessionMemoryRecord.builder()
            .sessionId(sessionId)
            .rootPlanId(agent != null ? agent.getAgentId() : null)
            .userRequest(userRequest)
            .createdAt(LocalDateTime.now())
            .updatedAt(LocalDateTime.now())
            .sections(new HashMap<>())
            .build();

        // 2. 提取各 Section
        if (agent != null) {
            // 提取当前状态
            record.updateSection(SessionMemorySection.CURRENT_STATE, extractCurrentState(agent));

            // 从 ThinkAct 步骤提取其他信息
            List<ThinkActRecord> steps = agent.getThinkActSteps();
            if (steps != null) {
                record.updateSection(SessionMemorySection.FILES, extractFiles(steps));
                record.updateSection(SessionMemorySection.ERRORS, extractErrors(steps));
                record.updateSection(SessionMemorySection.WORKLOG, extractWorklog(steps));
                record.updateSection(SessionMemorySection.DECISIONS, extractDecisions(steps));
                record.updateSection(SessionMemorySection.KEY_RESULTS, extractKeyResults(steps));
            }
        }

        // 3. 更新提取时间和 Token 计数
        record.setLastExtractionTime(LocalDateTime.now());
        record.recalculateTotalTokens();

        log.info("Built session memory for sessionId: {}, total tokens: {}",
            sessionId, record.getEstimatedTokens());

        return record;
    }

    /**
     * 压缩 Section 内容
     */
    @Override
    public String compressSection(String content, int targetTokens) {
        if (content == null || content.isEmpty()) {
            return content;
        }

        int currentTokens = content.length() / 4;
        if (currentTokens <= targetTokens) {
            return content;  // 不需要压缩
        }

        // 按行压缩，保留前面的行
        int targetChars = targetTokens * 4;
        String[] lines = content.split("\n");
        StringBuilder sb = new StringBuilder();

        for (String line : lines) {
            if (sb.length() + line.length() + 1 > targetChars) {
                sb.append("\n... (已截断)");  // 添加截断提示
                break;
            }
            sb.append(line).append("\n");
        }

        log.debug("Compressed section from {} to {} tokens", currentTokens, targetTokens);
        return sb.toString();
    }

    /**
     * 从 JSON 参数中提取文件路径
     * 使用正则表达式匹配 file_path/path/filepath 字段
     */
    private String extractFilePath(String parameters) {
        if (parameters == null || parameters.isEmpty()) {
            return null;
        }

        Matcher matcher = FILE_PATH_PATTERN.matcher(parameters);
        if (matcher.find()) {
            return matcher.group(2);  // 返回第二个捕获组（路径值）
        }

        return null;
    }

    /**
     * 检查内容是否包含错误关键词
     */
    private boolean containsError(String content) {
        if (content == null) {
            return false;
        }
        String lower = content.toLowerCase();
        return lower.contains("error") ||
               lower.contains("exception") ||
               lower.contains("failed") ||
               lower.contains("失败") ||
               lower.contains("错误");
    }

    /**
     * 截断文本
     * 
     * @param text 原文本
     * @param maxLength 最大长度
     * @return 截断后的文本
     */
    private String truncate(String text, int maxLength) {
        if (text == null) {
            return "";
        }
        if (text.length() <= maxLength) {
            return text;
        }
        return text.substring(0, maxLength) + "...";  // 添加省略号
    }
}
```

**关键点**：
- 使用正则表达式从 JSON 参数提取文件路径
- 各 Section 使用不同的截断长度：200、150、100、50
- `containsError` 方法简单检测错误关键词

---

## 四、服务层 (service)

### 4.1 SessionMemoryService.java

**作用**：定义 Session Memory 服务接口，管理 Session Memory 的生命周期。

```java
package cn.lightr.ai.agent.session.service;

import cn.lightr.ai.agent.recorder.entity.AgentExecutionRecord;
import cn.lightr.ai.agent.session.config.SessionMemoryProperties;
import cn.lightr.ai.agent.session.model.SessionMemoryRecord;
import reactor.core.publisher.Mono;

/**
 * Session Memory 服务接口
 *
 * @author Lightr
 */
public interface SessionMemoryService {

    /**
     * 初始化 Session Memory
     * 创建新的 Session Memory 记录
     * 
     * @param sessionId Session ID
     * @param userRequest 用户请求
     * @return Mono<SessionMemoryRecord>
     */
    Mono<SessionMemoryRecord> initialize(String sessionId, String userRequest);

    /**
     * 异步提取（后台执行，不阻塞）
     * 在 Agent 执行过程中，后台异步提取状态
     * 
     * @param sessionId Session ID
     * @param userRequest 用户请求
     * @param agent Agent 执行记录
     */
    void triggerExtractionAsync(String sessionId, String userRequest, AgentExecutionRecord agent);

    /**
     * 强制提取（同步执行）
     * 立即执行提取，阻塞等待完成
     * 
     * @param sessionId Session ID
     * @param userRequest 用户请求
     * @param agent Agent 执行记录
     * @return Mono<SessionMemoryRecord>
     */
    Mono<SessionMemoryRecord> forceExtraction(String sessionId, String userRequest, AgentExecutionRecord agent);

    /**
     * 获取 Session Memory
     * 
     * @param sessionId Session ID
     * @return Mono<SessionMemoryRecord>
     */
    Mono<SessionMemoryRecord> get(String sessionId);

    /**
     * 获取压缩后的摘要（用于注入 LLM）
     * 根据目标 Token 数压缩内容
     * 
     * @param sessionId Session ID
     * @param targetTokens 目标 Token 数
     * @return Mono<String> Markdown 摘要
     */
    Mono<String> getCompressedSummary(String sessionId, int targetTokens);

    /**
     * 清除 Session Memory
     * 
     * @param sessionId Session ID
     * @return Mono<Void>
     */
    Mono<Void> clear(String sessionId);

    /**
     * 判断是否需要触发提取
     * 根据 Token 数和工具调用数判断
     * 
     * @param currentTokenCount 当前 Token 数
     * @param toolCallCount 工具调用数
     * @return boolean
     */
    boolean shouldTriggerExtraction(int currentTokenCount, int toolCallCount);

    /**
     * 更新 Section
     * 
     * @param sessionId Session ID
     * @param sectionName Section 名称
     * @param content 内容
     * @return Mono<Void>
     */
    Mono<Void> updateSection(String sessionId, String sectionName, String content);

    /**
     * 获取配置属性
     * 
     * @return SessionMemoryProperties
     */
    SessionMemoryProperties getProperties();
}
```

---

### 4.2 DefaultSessionMemoryService.java

**作用**：默认服务实现，协调存储和提取器。

```java
package cn.lightr.ai.agent.session.service;

import cn.lightr.ai.agent.recorder.entity.AgentExecutionRecord;
import cn.lightr.ai.agent.session.config.SessionMemoryProperties;
import cn.lightr.ai.agent.session.extractor.SessionMemoryExtractor;
import cn.lightr.ai.agent.session.model.SessionMemoryRecord;
import cn.lightr.ai.agent.session.model.SessionMemorySection;
import cn.lightr.ai.agent.session.storage.SessionMemoryStorage;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.time.LocalDateTime;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Session Memory 服务默认实现
 *
 * @author Lightr
 */
@Slf4j
public class DefaultSessionMemoryService implements SessionMemoryService {

    private final SessionMemoryStorage storage;          // 存储实现
    private final SessionMemoryExtractor extractor;      // 提取器
    private final SessionMemoryProperties properties;    // 配置属性
    private final ExecutorService extractionExecutor;    // 异步提取线程池

    // 计数器：用于判断是否触发提取
    private final AtomicInteger tokenCounter = new AtomicInteger(0);
    private final AtomicInteger toolCallCounter = new AtomicInteger(0);
    private final AtomicInteger stepCounter = new AtomicInteger(0);

    /**
     * 构造函数
     */
    public DefaultSessionMemoryService(
            SessionMemoryStorage storage,
            SessionMemoryExtractor extractor,
            SessionMemoryProperties properties) {
        this.storage = storage;
        this.extractor = extractor;
        this.properties = properties;
        // 创建固定大小的线程池用于异步提取
        this.extractionExecutor = Executors.newFixedThreadPool(properties.getExtractionThreadPoolSize());
    }

    /**
     * 初始化 Session Memory
     */
    @Override
    public Mono<SessionMemoryRecord> initialize(String sessionId, String userRequest) {
        return Mono.fromCallable(() -> {
            // 创建初始记录
            SessionMemoryRecord record = SessionMemoryRecord.builder()
                .sessionId(sessionId)
                .userRequest(userRequest)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .sections(new java.util.HashMap<>())
                .estimatedTokens(0)
                .build();

            // 初始化默认 Section
            record.updateSection(SessionMemorySection.CURRENT_STATE, "任务初始化: " + userRequest);
            record.updateSection(SessionMemorySection.WORKLOG, "1. 任务开始\n");

            return record;
        })
        .flatMap(record -> storage.save(sessionId, record).thenReturn(record))  // 保存后返回记录
        .doOnSuccess(record -> {
            // 重置计数器（新任务开始）
            tokenCounter.set(0);
            toolCallCounter.set(0);
            stepCounter.set(0);
            log.info("Initialized session memory for sessionId: {}", sessionId);
        })
        .subscribeOn(Schedulers.boundedElastic());
    }

    /**
     * 异步提取（后台执行）
     */
    @Override
    public void triggerExtractionAsync(String sessionId, String userRequest, AgentExecutionRecord agent) {
        extractionExecutor.submit(() -> {
            try {
                // 1. 延迟执行，等待状态稳定
                Thread.sleep(properties.getExtractionDelayMs());

                // 2. 执行提取
                SessionMemoryRecord record = extractor.build(sessionId, userRequest, agent);

                // 3. 压缩各 Section
                compressRecord(record);

                // 4. 保存
                storage.save(sessionId, record).block();  // 在线程池中阻塞等待

                // 5. 重置计数器
                tokenCounter.set(0);
                toolCallCounter.set(0);

                log.info("Async extraction completed for sessionId: {}, tokens: {}",
                    sessionId, record.getEstimatedTokens());

            } catch (Exception e) {
                log.error("Async extraction failed for sessionId: {}", sessionId, e);
            }
        });
    }

    /**
     * 强制提取（同步执行）
     */
    @Override
    public Mono<SessionMemoryRecord> forceExtraction(String sessionId, String userRequest, AgentExecutionRecord agent) {
        return Mono.fromCallable(() -> {
            SessionMemoryRecord record = extractor.build(sessionId, userRequest, agent);
            compressRecord(record);
            return record;
        })
        .flatMap(record -> storage.save(sessionId, record).thenReturn(record))
        .doOnSuccess(record -> log.info("Force extraction completed for sessionId: {}", sessionId))
        .subscribeOn(Schedulers.boundedElastic());
    }

    /**
     * 获取 Session Memory
     */
    @Override
    public Mono<SessionMemoryRecord> get(String sessionId) {
        return storage.get(sessionId);
    }

    /**
     * 获取压缩后的摘要
     */
    @Override
    public Mono<String> getCompressedSummary(String sessionId, int targetTokens) {
        return storage.get(sessionId)
            .map(record -> {
                if (record == null) {
                    return "";
                }

                int currentTokens = record.getEstimatedTokens();

                // 如果不需要压缩，直接返回
                if (currentTokens <= targetTokens) {
                    return record.toSummaryMarkdown();
                }

                // 压缩超限的 Section
                for (SessionMemorySection section : record.getSections().values()) {
                    if (section.getEstimatedTokens() > properties.getMaxSectionTokens()) {
                        String compressed = extractor.compressSection(
                            section.getContent(),
                            properties.getMaxSectionTokens());
                        section.setContent(compressed);
                        section.setEstimatedTokens(section.calculateTokens());
                    }
                }

                record.recalculateTotalTokens();
                return record.toSummaryMarkdown();
            });
    }

    /**
     * 清除 Session Memory
     */
    @Override
    public Mono<Void> clear(String sessionId) {
        return storage.clear(sessionId)
            .doOnSuccess(v -> log.info("Cleared session memory for sessionId: {}", sessionId));
    }

    /**
     * 判断是否需要触发提取
     */
    @Override
    public boolean shouldTriggerExtraction(int currentTokenCount, int toolCallCount) {
        // 1. 步数检查（每 N 步检查一次）
        stepCounter.incrementAndGet();
        if (stepCounter.get() % properties.getExtractionIntervalSteps() != 0) {
            return false;  // 不是检查步数
        }

        // 2. Token 阈值检查
        boolean tokenThresholdMet = currentTokenCount >= properties.getMinTokensBetweenExtraction();

        // 3. 工具调用阈值检查
        boolean toolCallThresholdMet = toolCallCount >= properties.getMinToolCallsBetweenExtraction();

        // 任一阈值满足即可触发
        return tokenThresholdMet || toolCallThresholdMet;
    }

    /**
     * 更新 Section
     */
    @Override
    public Mono<Void> updateSection(String sessionId, String sectionName, String content) {
        return storage.updateSection(sessionId, sectionName, content)
            .doOnSuccess(v -> log.debug("Updated section '{}' for sessionId: {}", sectionName, sessionId));
    }

    /**
     * 压缩 Record 中的各 Section
     */
    private void compressRecord(SessionMemoryRecord record) {
        // 1. 压缩超限的 Section
        for (SessionMemorySection section : record.getSections().values()) {
            if (section.getEstimatedTokens() > properties.getMaxSectionTokens()) {
                String compressed = extractor.compressSection(
                    section.getContent(),
                    properties.getMaxSectionTokens());
                section.setContent(compressed);
                section.setEstimatedTokens(section.calculateTokens());
            }
        }
        record.recalculateTotalTokens();

        // 2. 如果总 Token 超限，进一步压缩（优先保留 CURRENT_STATE 和 ERRORS）
        if (record.getEstimatedTokens() > properties.getMaxTotalTokens()) {
            log.warn("Session memory exceeds max tokens: {}, compressing...",
                record.getEstimatedTokens());

            // 获取优先保留的内容
            String currentState = record.getSections().get(SessionMemorySection.CURRENT_STATE) != null
                ? record.getSections().get(SessionMemorySection.CURRENT_STATE).getContent() : "";
            String errors = record.getSections().get(SessionMemorySection.ERRORS) != null
                ? record.getSections().get(SessionMemorySection.ERRORS).getContent() : "";

            // 压缩其他 Section 到 500 Token
            for (String key : record.getSections().keySet()) {
                if (!key.equals(SessionMemorySection.CURRENT_STATE) &&
                    !key.equals(SessionMemorySection.ERRORS)) {
                    SessionMemorySection section = record.getSections().get(key);
                    if (section != null) {
                        String compressed = extractor.compressSection(section.getContent(), 500);
                        section.setContent(compressed);
                        section.setEstimatedTokens(section.calculateTokens());
                    }
                }
            }
            record.recalculateTotalTokens();
        }
    }

    /**
     * 增加工具调用计数
     */
    public void incrementToolCallCount(int count) {
        toolCallCounter.addAndGet(count);
    }

    /**
     * 增加 Token 计数
     */
    public void incrementTokenCount(int count) {
        tokenCounter.addAndGet(count);
    }

    /**
     * 关闭线程池
     */
    public void shutdown() {
        extractionExecutor.shutdown();
        log.info("Session memory extraction executor shutdown");
    }

    /**
     * 获取配置属性
     */
    @Override
    public SessionMemoryProperties getProperties() {
        return properties;
    }
}
```

**关键点**：
- 使用 `ExecutorService` 进行异步提取，避免阻塞 Agent 主流程
- 计数器机制控制提取触发频率
- 压缩策略优先保留 `CURRENT_STATE` 和 `ERRORS`

---

## 五、配置层 (config)

### 5.1 SessionMemoryProperties.java

**作用**：定义 Session Memory 的配置属性。

```java
package cn.lightr.ai.agent.session.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Session Memory 配置属性
 *
 * @author Lightr
 */
@Data
@ConfigurationProperties(prefix = "light-ai.session-memory")  // 绑定配置文件前缀
public class SessionMemoryProperties {

    /**
     * 是否启用 Session Memory
     * 默认启用
     */
    private boolean enabled = true;

    /**
     * 存储类型: IN_MEMORY, FILE
     * 默认内存存储
     */
    private String storageType = "IN_MEMORY";

    /**
     * 文件存储路径（FILE 类型）
     * 默认：./.claude/session-memory
     */
    private String fileStoragePath = "./.claude/session-memory";

    /**
     * 提取间隔步数
     * 每 5 步检查是否需要触发提取
     */
    private int extractionIntervalSteps = 5;

    /**
     * 提取延迟（毫秒）
     * 异步提取前的等待时间，等待状态稳定
     */
    private int extractionDelayMs = 500;

    /**
     * 触发提取的最小 Token 数
     * 当 Token 数超过此值时考虑触发提取
     */
    private int minTokensBetweenExtraction = 40000;

    /**
     * 触发提取的最小工具调用数
     * 当工具调用数超过此值时考虑触发提取
     */
    private int minToolCallsBetweenExtraction = 10;

    /**
     * Section 最大 Token 数
     * 单个 Section 的 Token 上限
     */
    private int maxSectionTokens = 2000;

    /**
     * 总最大 Token 数
     * Session Memory 总 Token 上限
     */
    private int maxTotalTokens = 12000;

    /**
     * 注入触发 Token 数
     * 当对话 Token 数超过此值时，触发 Session Memory 注入
     */
    private int injectionTriggerTokens = 80000;

    /**
     * 注入目标 Token 数
     * 注入 Session Memory 后的目标 Token 数
     */
    private int injectionTargetTokens = 15000;

    /**
     * 异步提取线程池大小
     */
    private int extractionThreadPoolSize = 2;

    /**
     * 获取压缩触发阈值
     * 与 minTokensBetweenExtraction 相同
     */
    public int getCompressionTriggerTokens() {
        return minTokensBetweenExtraction;
    }
}
```

**配置文件示例 (application.yml)**：
```yaml
light-ai:
  session-memory:
    enabled: true
    storage-type: IN_MEMORY
    extraction-interval-steps: 5
    extraction-delay-ms: 500
    min-tokens-between-extraction: 40000
    max-section-tokens: 2000
    max-total-tokens: 12000
```

---

### 5.2 SessionMemoryAutoConfiguration.java

**作用**：Spring Boot 自动配置，创建各组件的 Bean。

```java
package cn.lightr.ai.agent.session.config;

import cn.lightr.ai.agent.session.extractor.DefaultSessionMemoryExtractor;
import cn.lightr.ai.agent.session.extractor.SessionMemoryExtractor;
import cn.lightr.ai.agent.session.service.DefaultSessionMemoryService;
import cn.lightr.ai.agent.session.service.SessionMemoryService;
import cn.lightr.ai.agent.session.storage.ConversationHistoryStorage;
import cn.lightr.ai.agent.session.storage.InMemorySessionMemoryStorage;
import cn.lightr.ai.agent.session.storage.SessionMemoryStorage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * Session Memory 自动配置
 *
 * @author Lightr
 */
@Slf4j
@AutoConfiguration                                        // 标记为自动配置类
@EnableConfigurationProperties(SessionMemoryProperties.class)  // 启用配置属性绑定
@ConditionalOnProperty(name = "light-ai.session-memory.enabled", havingValue = "true", matchIfMissing = true)  // 条件启用
public class SessionMemoryAutoConfiguration {

    /**
     * 创建 SessionMemoryStorage Bean
     * 根据配置选择存储类型
     */
    @Bean
    @ConditionalOnMissingBean(SessionMemoryStorage.class)  // 如果没有自定义实现，则使用默认
    public SessionMemoryStorage sessionMemoryStorage(SessionMemoryProperties properties) {
        String storageType = properties.getStorageType();
        log.info("Initializing Session Memory storage: {}", storageType);

        switch (storageType.toUpperCase()) {
            case "IN_MEMORY":
                return new InMemorySessionMemoryStorage();  // 内存存储
            case "FILE":
                // TODO: 实现 FileSessionMemoryStorage
                log.warn("FILE storage not implemented, falling back to IN_MEMORY");
                return new InMemorySessionMemoryStorage();  // 回退到内存
            default:
                log.warn("Unknown storage type: {}, falling back to IN_MEMORY", storageType);
                return new InMemorySessionMemoryStorage();
        }
    }

    /**
     * 创建 ConversationHistoryStorage Bean
     * 对话历史存储（独立于 Session Memory）
     */
    @Bean
    @ConditionalOnMissingBean(ConversationHistoryStorage.class)
    public ConversationHistoryStorage conversationHistoryStorage() {
        log.info("Initializing Conversation History Storage");
        return new ConversationHistoryStorage();
    }

    /**
     * 创建 SessionMemoryExtractor Bean
     */
    @Bean
    @ConditionalOnMissingBean(SessionMemoryExtractor.class)
    public SessionMemoryExtractor sessionMemoryExtractor() {
        log.info("Initializing Default Session Memory Extractor");
        return new DefaultSessionMemoryExtractor();
    }

    /**
     * 创建 SessionMemoryService Bean
     * 注入 Storage、Extractor、Properties
     */
    @Bean
    @ConditionalOnMissingBean(SessionMemoryService.class)
    public SessionMemoryService sessionMemoryService(
            SessionMemoryStorage storage,
            SessionMemoryExtractor extractor,
            SessionMemoryProperties properties) {
        log.info("Initializing Default Session Memory Service");
        return new DefaultSessionMemoryService(storage, extractor, properties);
    }
}
```

**关键点**：
- `@ConditionalOnMissingBean` 允许用户自定义实现覆盖默认实现
- `@ConditionalOnProperty` 允许通过配置禁用整个模块

---

## 六、关联关系图

```
┌─────────────────────────────────────────────────────────────────────┐
│                        SessionMemoryAutoConfiguration               │
│                            (自动配置入口)                            │
└─────────────────────────────────────────────────────────────────────┘
                                    │
                                    │ 创建 Bean
                                    ▼
┌──────────────────┐  ┌──────────────────┐  ┌───────────────────────┐
│SessionMemoryProps│  │SessionMemoryExtr │  │ SessionMemoryStorage  │
│   (配置属性)     │  │   (提取器接口)    │  │     (存储接口)        │
└──────────────────┘  └──────────────────┘  └───────────────────────┘
         │                     │                       │
         │                     │                       │
         │                     ▼                       ▼
         │           ┌──────────────────┐   ┌─────────────────────┐
         │           │DefaultSessionMem │   │InMemorySessionMem   │
         │           │  Extractor       │   │   Storage           │
         │           │  (默认实现)      │   │  (内存存储实现)     │
         │           └──────────────────┘   └─────────────────────┘
         │                     │
         └─────────────────────┼─────────────────────────────
                               │
                               ▼
                   ┌──────────────────────────┐
                   │  DefaultSessionMemory    │
                   │     Service              │
                   │   (服务协调层)           │
                   └──────────────────────────┘
                               │
                               │ 使用
                               ▼
                   ┌──────────────────────────┐
                   │  SessionMemoryRecord     │
                   │   (数据模型)             │
                   │                          │
                   │  ├── sessionId           │
                   │  ├── userRequest         │
                   │  └── sections (Map)      │
                   │       ├── current_state  │
                   │       ├── files          │
                   │       ├── errors         │
                   │       ├── worklog        │
                   │       ├── decisions      │
                   │       └── key_results    │
                   └──────────────────────────┘


┌─────────────────────────────────────────────────────────────────────┐
│                    ConversationHistoryStorage                       │
│                      (对话历史存储 - 独立模块)                       │
│                                                                     │
│  存储: ConcurrentHashMap<sessionId, List<Message>>                 │
│  内容: [user, assistant, user(tool_result), assistant, ...]        │
└─────────────────────────────────────────────────────────────────────┘
```

---

## 七、与 Agent 的集成关系

### 7.1 AgentBuilderFactory 集成

```java
// AgentBuilderFactory 创建 Agent 时：
if (conversationHistoryStorage != null && sessionId != null) {
    // 加载历史对话
    List<Message> savedHistory = conversationHistoryStorage.get(sessionId).block();
    if (savedHistory != null && !savedHistory.isEmpty()) {
        agent.setAgentMessages(savedHistory);  // 设置历史到 agentMessages
    }
}
```

### 7.2 DynamicAgent 集成

```java
// DynamicAgent 任务完成时保存历史：
@Override
protected void handleCompletedExecution(AgentState finalState, List<AgentExecResult> results) {
    // 保存对话历史
    if (conversationHistoryStorage != null && sessionId != null && !agentMessages.isEmpty()) {
        conversationHistoryStorage.save(sessionId, agentMessages)
            .subscribe(v -> log.info("Conversation history saved..."));
    }

    // 强制提取 Session Memory
    if (sessionMemoryService != null && sessionId != null && currentExecutionRecord != null) {
        sessionMemoryService.forceExtraction(sessionId, nextStepPrompt, currentExecutionRecord)
            .subscribe(record -> log.info("Session Memory saved..."));
    }
}

// DynamicAgent 压缩时注入 Session Memory：
protected List<Message> compressWithSessionMemory(List<Message> messages, int currentTokenCount) {
    if (sessionMemoryService != null && sessionId != null) {
        // 获取压缩摘要
        String summary = sessionMemoryService.getCompressedSummary(sessionId, targetTokens).block();
        
        // 注入到第一条 user 消息开头
        // <session-memory-summary> + original content
    }
}
```

---

## 八、数据流详解

### 8.1 初始化流程

```
1. 用户发起请求（带 sessionId）
   │
   ▼
2. AgentBuilderFactory.createConfigurableBuilder()
   │
   ├─ conversationHistoryStorage.get(sessionId)
   │     → 返回 List<Message> 历史对话
   │     → agent.setAgentMessages(savedHistory)
   │
   └─ sessionMemoryService.initialize(sessionId, userRequest)
         → 创建初始 SessionMemoryRecord
         → storage.save(sessionId, record)
```

### 8.2 执行流程

```
1. Agent 执行任务
   │
   ├─ 每步检查: shouldTriggerExtraction(tokenCount, toolCallCount)
   │     → 每 5 步检查
   │     → Token 或工具调用数超阈值 → triggerExtractionAsync()
   │
   ├─ 触发异步提取:
   │     extractionExecutor.submit(() -> {
   │         Thread.sleep(500ms)               // 等待稳定
   │         extractor.build(sessionId, request, agent)  // 提取
   │         compressRecord(record)             // 压缩
   │         storage.save(sessionId, record)    // 保存
   │     })
   │
   └─ 任务完成: handleCompletedExecution()
         conversationHistoryStorage.save(sessionId, agentMessages)  // 保存对话历史
         sessionMemoryService.forceExtraction(...)                  // 强制提取
```

### 8.3 压缩注入流程

```
1. checkAndCompressIfNeeded() 检测 Token 超限 (>40000)
   │
   ▼
2. compressWithSessionMemory()
   │
   ├─ sessionMemoryService.getCompressedSummary(sessionId, targetTokens)
   │     → storage.get(sessionId)
   │     → 压缩各 Section 到 maxSectionTokens
   │     → record.toSummaryMarkdown()
   │
   ▼
3. 构建压缩消息:
   │
   ├─ 保留 SystemMessage
   ├─ 第一条 UserMessage: prepend <session-memory-summary>
   │     "写一篇春天的作文" → 
   │     "<session-memory-summary>\n# CURRENT STATE\n...\n</session-memory-summary>\n\n写一篇春天的作文"
   │
   └─ 保留最近消息 (30%)
```

---

## 九、两个存储的区别

| 特性 | SessionMemoryStorage | ConversationHistoryStorage |
|------|---------------------|--------------------------|
| **存储内容** | SessionMemoryRecord（结构化） | List<Message>（原始消息） |
| **数据格式** | Markdown Sections | Spring AI Message 对象 |
| **用途** | 压缩时注入 LLM | 跨请求保持对话上下文 |
| **触发时机** | 步数/Token 阈值触发提取 | 任务完成时保存 |
| **存储位置** | sessionId → Record | sessionId → Messages |
| **内容示例** | `# CURRENT STATE\n状态: RUNNING\n...` | `[UserMessage, AssistantMessage, ...]` |

---

## 十、总结

**Session Memory 模块**：借鉴 Claude Code 的 Session Memory 机制，用于：
1. 结构化存储 Agent 执行状态（6 个 Section）
2. 在对话历史压缩时注入摘要，保持任务上下文
3. 支持异步提取，不阻塞 Agent 主流程

**ConversationHistoryStorage**：独立模块，用于：
1. 存储完整对话历史（消息链）
2. 跨请求加载历史，保持对话连贯性

**设计亮点**：
- 接口化设计，易于扩展（FILE、Redis 存储）
- 异步提取不阻塞主流程
- Token 控制防止注入内容过长
- 优先保留关键 Section（CURRENT_STATE、ERRORS）

**待实现**：
- FileSessionMemoryStorage（文件持久化）
- Session Memory 注入的实际效果验证