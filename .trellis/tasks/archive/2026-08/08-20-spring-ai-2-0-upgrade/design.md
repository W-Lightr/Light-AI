# Spring AI 2.0 + Spring Boot 4.0 升级 — 技术设计

## 1. 总体策略

分层适配，自底向上：

```
依赖层(dependencies) → MCP 层(client/server) → core Provider 层 → agent 工具调用层 → chat-memory 层 → 验证收尾
```

核心思路：**所有 2.0 破坏性变更收敛在桥接/适配类内部**（`SpringAIEngine` / `ChatOptionsBuilder` / `AIEngineFactory` / MCP autoconfigure 等），对外 API（`cn.lightr.ai.*`）签名与行为不变。

## 2. 依赖层（light-ai-dependencies）

- `spring-ai.version`：1.1.4 → **2.0.0**
- `spring-boot.version`：3.5.7 → **4.0.7**
- 删除 `spring-ai-zhipuai` 坐标
- 2.0 BOM 中需核对仍在的坐标：`spring-ai-openai`、`spring-ai-anthropic`、`spring-ai-mcp`、`spring-ai-mcp-annotations`、`spring-ai-starter-model-chat-memory`
- 移除 `org.springaicommunity:mcp-annotations`（2.0 已并入 `spring-ai-mcp-annotations`）
- MCP transport 坐标核对：`io.modelcontextprotocol.sdk:mcp-spring-webmvc` 的 groupId/包名在 2.0 有变更，需确认并同步（可能改为 `org.springframework.ai` 或 SDK 2.0 新坐标）
- 升级后先跑 `mvn -N validate` + `mvn -DskipTests compile` 建立**编译错误清单**，作为后续修复的驱动

## 3. MCP 层（light-ai-mcp-client / light-ai-mcp-server）— 破坏最大

### 3.1 注解包迁移
`org.springaicommunity.mcp.annotation.*` → `org.springframework.ai.mcp.annotation.*`
涉及文件（已核对）：
- `McpClientAnnotationScannerAutoConfiguration`（McpElicitation/McpLogging/McpProgress/McpPromptListChanged/McpResourceListChanged/McpSampling/McpToolListChanged 等）
- `McpServerAnnotationScannerAutoConfiguration`（McpComplete/McpPrompt/McpResource/McpTool）

### 3.2 Client Customizer 合并
`McpAsyncClientCustomizer` / `McpSyncClientCustomizer` → 统一的 `McpClientCustomizer<TransportBuilder>`
涉及：`McpAsyncClientConfigurer` / `McpSyncClientConfigurer` 重构；`McpSyncHttpClientRequestCustomizer`/`McpAsyncHttpClientRequestCustomizer` 迁移（builder 类型取决于 transport：SSE vs Streamable HTTP）

### 3.3 MCP Java SDK 1.1.x → 2.0.0
- `CreateMessageRequest.builder()` → `CreateMessageRequest.builder(messages, maxTokens)`（maxTokens 必填）
- 服务端工具入参校验默认开启：`@McpTool` 自动生成 JSON schema，与校验器兼容，一般无需动作；需要兼容旧客户端时可 `validateToolInputs(false)`

### 3.4 annotation.spring 内部类核对
`org.springframework.ai.mcp.annotation.spring.*`（`ClientMcpAsyncHandlersRegistry` / `ClientMcpSyncHandlersRegistry` / `AbstractMcpAnnotatedBeans` / `AbstractAnnotatedMethodBeanPostProcessor` / `AbstractAnnotatedMethodBeanFactoryInitializationAotProcessor` / `SyncMcpAnnotationProviders` / `AsyncMcpAnnotationProviders`）在 2.0 的包结构是否保留 —— 编译期逐一确认，是本任务最大隐性返工点。

### 3.5 MCP 依赖坐标变化（已核实，官方文档确认）

| 当前坐标 (1.1.4) | 2.0 变化 | 动作 |
|---|---|---|
| `org.springframework.ai:spring-ai-mcp`（client+server 均用） | 裸核心库是否在 2.0 BOM 保留需核对；官方 2.0 推荐改用 starter | 阶段 1 核对，必要时换 `spring-ai-starter-mcp-client` / `spring-ai-starter-mcp-server` |
| `org.springframework.ai:spring-ai-mcp-annotations` | 保留（原 `org.springaicommunity:mcp-annotations` 并入此模块） | 保留 |
| `io.modelcontextprotocol.sdk:mcp-spring-webflux`（client） | **groupId → `org.springframework.ai:mcp-spring-webflux`**，Java 包名变更；BOM 管理版本 | 改坐标 |
| `io.modelcontextprotocol.sdk:mcp-spring-webmvc`（server） | **groupId → `org.springframework.ai:mcp-spring-webmvc`**，Java 包名变更；BOM 管理版本 | 改坐标 |
| （无） | 自动装配拆分：单体 `spring-ai-spring-boot-autoconfigure` 拆为 `spring-ai-autoconfigure-mcp-client` / `spring-ai-autoconfigure-mcp-server`（starter 传递引入） | 若走 starter 则自动携带 |

### 3.6 自动装配变化（对项目 20 个自研 @AutoConfiguration 的影响）

项目 mcp 模块有 20 个自研 autoconfigure 类（`McpClientAutoConfiguration`、`StdioTransportAutoConfiguration`、`SseWebFluxTransportAutoConfiguration`、`StreamableHttpWebFluxTransportAutoConfiguration`、两个 `ToolsChangeEventEmmiter`、两个 `ClientConfigurer`、两个 annotation 扫描器等），其引用的 Spring AI 类在 2.0 的变动：

| 项目引用类 | 2.0 变化 | 影响位置 |
|---|---|---|
| `McpAsyncClientCustomizer` / `McpSyncClientCustomizer` | **删除** → `McpClientCustomizer<TransportBuilder>`；Configurer 构造参数改为 `List<McpClientCustomizer<?>>` | `McpAsyncClientConfigurer` / `McpSyncClientConfigurer` |
| SDK 级 `McpSyncHttpClientRequestCustomizer` / `McpAsyncHttpClientRequestCustomizer` | transport autoconfig **不再应用**，改走 `McpClientCustomizer<…Transport.Builder>` | 若有自定义 transport customizer 需迁移 |
| `McpToolsChangedEvent` | 核对包结构是否保留（项目 2 个事件发射器用到） | `McpAsyncToolsChangeEventEmmiter` / `McpSyncToolsChangeEventEmmiter` |
| `DefaultMcpToolNamePrefixGenerator` / `McpToolNamePrefixGenerator` / `McpToolFilter` | 核对 2.0 位置 | `McpToolCallbackAutoConfiguration` 等 |
| `SyncMcpToolCallbackProvider` / `AsyncMcpToolCallbackProvider` | 核对（agent 层也注入） | client + agent |
| `org.springaicommunity.mcp.annotation.*` | → `org.springframework.ai.mcp.annotation.*` | 2 个扫描器 |
| `org.springframework.ai.mcp.annotation.spring.*`（registries/BPP/AOT） | 2.0 结构核对 | client 扫描器 |
| WebMvc `ServerTransportSecurityValidator` | header 统一小写，混合大小写查找失效 | server 端自定义 validator（若有） |
| 服务端工具入参校验 | 默认开启；`@McpTool` 自动 schema 兼容 | server 端，一般无动作 |
| `Tool.inputSchema()` | `JsonSchema` → `Map<String,Object>`（`@McpTool`/Provider 使用不受影响） | 直接使用 SDK 类型处 |

### 3.7 自动化迁移（官方 OpenRewrite）
优先运行官方 recipe 完成 import 与依赖自动改写，再手动处理 recipe 未覆盖的部分：
```shell
mvn org.openrewrite.maven:rewrite-maven-plugin:6.32.0:run \
  -Drewrite.configLocation=https://raw.githubusercontent.com/spring-projects/spring-ai/refs/heads/main/src/rewrite/migrate-to-2-0-0-M3.yaml \
  -Drewrite.activeRecipes=org.springframework.ai.migration.M3MigrateMcpAnnotations,org.springframework.ai.migration.M3MigrateMcpClientCustomizer \
  -Dmaven.compiler.failOnError=false
```

## 4. core Provider 层（light-ai-core）

### 4.1 zhipuai 移除（3 个文件）
- `ReasoningConstants`：删除 zhipuai 相关常量
- `AIEngineFactory`：删除 zhipuai 引擎创建分支
- `ChatOptionsBuilder`：删除 `buildZhiPuAiChatOptions` 分支与 import

### 4.2 OpenAI / Anthropic 适配
- `AIEngineFactory`：`new SimpleApiKey(...)`（line 110）—— 核对 2.0 中 `org.springframework.ai.model.SimpleApiKey` 的位置/构造；Anthropic 若用直接构造则改 `AnthropicChatModel.builder()`（官方 SDK 化）
- `ChatOptionsBuilder`：OpenAI 分支保留（OpenAiChatOptions builder 的 `toolCallbacks`/`toolContext`/`internalToolExecutionEnabled`/`reasoningEffort`/`extraBody` 用法逐项核对）；被注释的 Anthropic 分支若启用需 builder 化
- `SpringAIEngine`：`ChatModel.call(prompt)` 直连路径 —— 2.0 中 prompt 仍要求携带完整 build 的 ChatOptions（已确认不受 ChatClient options-builder 破坏影响），但需核对 `ChatModel.call` 返回 `ChatResponse` 结构无破坏
- `Usage` 接口新增 `getCacheReadInputTokens()`/`getCacheWriteInputTokens()`（默认方法，不破坏）

## 5. agent 工具调用层（light-ai-agent）

- `AgentAutoConfiguration`：`ObjectProvider<SyncMcpToolCallbackProvider>` / `AsyncMcpToolCallbackProvider` 注入 —— 核对 2.0 中这两个 MCP provider 类的存在与结构
- `DynamicAgent`：`internalToolExecutionEnabled(false)` 手动工具执行分支 —— 2.0 中 ToolCallingAdvisor 自动注册机制变化，需验证行为等价
- `MethodToolCallbackProvider` 异常类型：`IllegalStateException` → `IllegalArgumentException`（若代码有捕获则同步）
- `ToolCallbacks` / `@Tool` / `ToolDefinition` 包路径核对（`org.springframework.ai.tool.*` 是否保留）
- 项目自研 `cn.lightr.ai.agent.core.ToolCallbackProvider` 包装器：内部调用 Spring 接口签名核对

## 6. chat-memory 层（light-ai-chat-memory）

- `spring-ai-starter-model-chat-memory` 在 2.0 的坐标与包名核对（chat memory 仓库化命名规范）
- 自研 `ChatMemoryStorage` / `ChatMemoryMiddleware` / `ChatMemoryStreamMiddleware` 封装保持不动，仅适配底层 Spring AI 包变化
- 未使用 `MessageWindowChatMemory`/`ChatMemoryRetriever` 等原生实现（已核对），依赖面小

## 7. 兼容性与回滚策略

- **对外 API 不变**：`cn.lightr.ai.*` 引擎、agent、memory 公共接口签名保持；2.0 变更全部隔离在桥接类内
- **配置兼容**：`application.yml` 中 `spring.ai.*` 配置按 2.0 变更核对（如 `spring.ai.model.*` 选择器、MCP 相关配置）
- **分支隔离**：独立分支 `upgrade/spring-ai-2-0`，master 不受影响
- **Checkpoint 回滚**：每个模块编译通过后提交一个 checkpoint；失败 `git checkout` 回退上一 checkpoint
- **发布后置**：私有仓库发布放在最后，发布失败不影响 master
