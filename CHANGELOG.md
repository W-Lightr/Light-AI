# Changelog

本文件记录 light-ai 各版本的重要变更。格式参考 [Keep a Changelog](https://keepachangelog.com/zh-CN/1.1.0/)。

## [2.0.0] - 2026-08-21

### 升级

- **Spring AI 1.1.4 → 2.0.0、Spring Boot 3.5.7 → 4.0.7**，全模块迁移完成（core / mcp-client / mcp-server / agent / chat-memory）
- MCP 层同步升级到 **MCP SDK 2.0.0**，JSON 层迁移到 **Jackson 3**（`tools.jackson`）

### 破坏性变更

- **移除智谱 AI（zhipu）支持**：仅支持 OpenAI 与 Anthropic
- `MessageType.fromValue(String)` 移除：chat-memory 存储读取端改用 `getValue()` 匹配
- MCP Customizer 重构：`McpSyncClientCustomizer`/`McpAsyncClientCustomizer` → 泛型 `McpClientCustomizer<B>`
- MCP transport 包迁移：`WebFluxSseClientTransport`/`WebClientStreamableHttpTransport` 移至 `org.springframework.ai.mcp.client.webflux.transport`；SSE builder 改为构造器 `new Builder(webClientBuilder)`
- MCP 注解包迁移：`org.springaicommunity.mcp.annotation.*` → `org.springframework.ai.mcp.annotation.*`

## [1.0.2] - 2026-08-20

### 修复

- **`LightAIClient.chat()`（非流式）丢失 `internalToolExecutionEnabled`，导致工具调用不执行**
  - 现象：业务侧通过 `LightAIClient.chat(ChatRequest)`（非流式）发起带 MCP 工具的对话，`ChatRequest` 已设置 `toolCallbacks` 与 `internalToolExecutionEnabled=true`，模型正确返回 `tool_calls`，但 Spring AI 不执行工具、不发起第二轮调用，直接把首条响应作为最终结果返回（content 为空或仅文本）。
  - 根因：`chat()` 构建 `MiddlewareContext` 时拷贝了 `toolCallbacks`/`toolContext`/`metadata`，漏掉 `internalToolExecutionEnabled`；而 `chatStream()` 一直有拷贝该字段，故流式正常。字段缺失后 `ChatOptionsBuilder` 将其视为 `false`，Spring AI 判定不执行工具循环。
  - 修复：`chat()` 补齐 `.internalToolExecutionEnabled(request.getInternalToolExecutionEnabled())`，与 `chatStream()` 保持一致。
  - 影响面：仅修复非流式 `chat()` 的工具执行透传；流式行为不受影响；未显式设置该字段（默认 false）的调用方行为不变。
