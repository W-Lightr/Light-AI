# Spring AI 2.0 + Spring Boot 4.0 Migration Contracts

> Version baseline and breaking-change contracts for this project, upgraded from
> Spring AI 1.1.4 + Spring Boot 3.5.7. Future work must write against these contracts.

## 1. Scope / Trigger

- Trigger: full-framework upgrade. Every 2.0-breaking API below must be written correctly going forward.
- Modules affected: `light-ai-core`, `light-ai-mcp` (client + server), `light-ai-agent`, `light-ai-chat-memory`.
- **zhipuai support REMOVED** — `org.springframework.ai:spring-ai-zhipuai` is deleted; only OpenAI + Anthropic are supported.

## 2. Version Baseline

| Coordinate | Version | Notes |
|---|---|---|
| `spring-ai.version` | 2.0.0 | managed via `spring-ai-bom` |
| `spring-boot.version` | 4.0.7 | |
| `io.modelcontextprotocol.sdk:mcp` | 2.0.0 | aggregate POM — do NOT declare directly, BOM-managed |
| `mcp-spring-webmvc` / `mcp-spring-webflux` | 2.0.0 | groupId is `org.springframework.ai` (not `io.modelcontextprotocol`) |
| `tools.jackson` (Jackson 3) | 3.1.x | used for the MCP JSON layer |
| Java | 17 | verified compiling under Boot 4.0.7 |

## 3. Breaking-Change Contracts

### 3.1 MessageType (chat-memory)

- 1.1.4 had `MessageType.fromValue(String)`; **2.0 removed it** — only `valueOf(String)` + `getValue()` remain.
- WRITE: `.type(msg.getMessageType().getValue())` — stores the lowercase value (e.g. `"user"`).
- READ: match by value (semantic equivalent of `fromValue`):

```java
MessageType messageType = Arrays.stream(MessageType.values())
    .filter(t -> t.getValue().equals(record.getType()))
    .findFirst()
    .orElseThrow(() -> new IllegalArgumentException("Unknown message type: " + record.getType()));
```

- `MessageType` still contains `TOOL`; any `switch (MessageType)` must keep a `default` branch.

### 3.2 MCP Client Customizer

- 1.1.4: `McpSyncClientCustomizer` / `McpAsyncClientCustomizer` — **removed in 2.0**.
- 2.0: generic `org.springframework.ai.mcp.customizer.McpClientCustomizer<B>` with `customize(String name, B builder)`.
- Use `McpClientCustomizer<McpClient.SyncSpec>` / `McpClientCustomizer<McpClient.AsyncSpec>`; inject via `ObjectProvider<McpClientCustomizer<McpClient.SyncSpec>>`.

### 3.3 Transport classes (package moves)

Client (webflux):

- `WebFluxSseClientTransport` → `org.springframework.ai.mcp.client.webflux.transport`
- `WebClientStreamableHttpTransport` → `org.springframework.ai.mcp.client.webflux.transport`
- SSE builder is a **constructor**: `new WebFluxSseClientTransport.Builder(webClientBuilder)` — NOT a static `builder()`.
- Streamable builder stays static: `WebClientStreamableHttpTransport.builder(webClientBuilder)`.

Server (webmvc): `WebMvcSseServerTransportProvider`, `WebMvcStreamableServerTransportProvider`, `WebMvcStatelessServerTransport` → `org.springframework.ai.mcp.server.webmvc.transport`.

### 3.4 Annotation packages

- 1.1.4: `org.springaicommunity.mcp.annotation.*` → **2.0: `org.springframework.ai.mcp.annotation.*`**.
- Client annotations (7): `McpLogging`, `McpSampling`, `McpElicitation`, `McpProgress`, `McpToolListChanged`, `McpResourceListChanged`, `McpPromptListChanged`.
- Internal registries kept under `org.springframework.ai.mcp.annotation.spring.*`: `ClientMcpAsyncHandlersRegistry`, `ClientMcpSyncHandlersRegistry`, `scan.AbstractAnnotatedMethodBeanPostProcessor`, `scan.AbstractAnnotatedMethodBeanFactoryInitializationAotProcessor`, `scan.AbstractMcpAnnotatedBeans`.
- `SyncMcpToolCallbackProvider` / `AsyncMcpToolCallbackProvider` remain in `org.springframework.ai.mcp` (unchanged).

### 3.5 Jackson 3 (MCP JSON layer)

- Use `tools.jackson.databind.json.JsonMapper` + `io.modelcontextprotocol.json.jackson3.JacksonMcpJsonMapper` (constructor takes a `JsonMapper`; `JsonMapper` has a no-arg constructor).
- `@JsonInclude` does NOT exist in Jackson 3 — keep Jackson 2 `com.fasterxml.jackson.annotation.JsonInclude`; `changeDefaultPropertyInclusion(v -> v.withValueInclusion(JsonInclude.Include.NON_NULL))` accepts Jackson 2's `Value`.
- `chat-memory` storage keeps its own Jackson 2 `ObjectMapper` — unrelated to the MCP JSON layer, leave as-is.

### 3.6 Tool execution model (ChatOptions vs ChatRequest)

- **Spring AI 2.0 removed `internalToolExecutionEnabled` from `ChatOptions`**; `ChatModel` no longer internally executes tools in the legacy 1.x sense (tool execution is delegated to a `ToolCallingManager`).
- light-ai keeps its **own** `internalToolExecutionEnabled` flag on `ChatRequest` / `EngineChatRequest` / `MiddlewareContext` (default `false`) — it is NOT written into `ChatOptions`.
- Two execution paths:

  **Path A — LightAIClient.chat() with flag ON** (`SpringAIEngine`):
  - `ChatRequest.internalToolExecutionEnabled == true` → `SpringAIEngine.chat()` runs a **manual tool loop**: `DefaultToolCallingManager` (`StaticToolCallbackResolver` + `DefaultToolExecutionExceptionProcessor(true)`, `ObservationRegistry.NOOP`) executes `response.getResult().getOutput().getToolCalls()`, re-prompts with `executionResult.conversationHistory()`, capped at `MAX_TOOL_ITERATIONS = 10`.
  - Assistant tool-call messages round-trip via `ReqMessage.toolCalls` (`List<ToolCall>`) → `convertMessage` rebuilds `AssistantMessage.ToolCall` (id/type/function) — 4-arg `ReqMessage` constructor + `toolCalls(...)` builder are the 2.0 additions.

  **Path B — agent manual execution**, `DynamicAgent.executeWithRetry()` and `LightAIClient` streaming set `internalToolExecutionEnabled(false)`; the caller reads `getToolCallList()` and executes tools itself, appends results to history, and continues.

  ```java
  // Path A core loop (SpringAIEngine, Spring AI 2.0)
  ChatResponse response = chatModel.call(prompt);
  if (Boolean.TRUE.equals(request.getInternalToolExecutionEnabled()) && response.hasToolCalls()) {
      int iteration = 0;
      while (response.hasToolCalls() && iteration < MAX_TOOL_ITERATIONS) {
          ToolExecutionResult r = toolCallingManager.executeToolCalls(prompt, response);
          prompt = new Prompt(r.conversationHistory(), runtimeOptions);
          response = chatModel.call(prompt);
      }
  }
  ```

### 3.7 Jackson 2 ObjectMapper fallback (Boot 4)

- Spring Boot 4.0 defaults to **Jackson 3 (`tools.jackson`)** and no longer registers a Jackson 2 `com.fasterxml.jackson.databind.ObjectMapper`.
- `LightAiAutoConfiguration` provides a fallback: `@Bean @ConditionalOnMissingBean @ConditionalOnClass(name="com.fasterxml.jackson.databind.ObjectMapper") ObjectMapper objectMapper()` (Jackson 2 arrives transitively via the Anthropic/OpenAI SDKs).
- Do NOT remove that fallback bean; `JsonConfigSource` and other core parsing is Jackson 2 based.

### 3.8 Agent run-with-recording prompt wiring

- `DynamicAgent.nextStepPrompt` is **NOT final** (declared `protected String`); `initializeExecutionRecord(agentRequest)` writes the user request into it so `getNextStepWithEnvMessage()` sends the real task instead of the builder placeholder `"Please continue with the task."`. Re-introducing `final` silently reverts agent smoke to "LLM never receives the task".
- Standalone agents (no plan context) get a synthetic `currentPlanId = UUID.randomUUID().toString()` so execution recording still works.

## 4. Common Mistakes (2.0 upgrade)

| Symptom | Cause | Fix |
|---|---|---|
| `找不到符号 fromValue` | 2.0 removed `MessageType.fromValue` | stream match by `getValue()` (see 3.1) |
| `McpSyncClientCustomizer 未找到` | removed in 2.0 | `McpClientCustomizer<McpClient.SyncSpec>` (see 3.2) |
| `package org.springaicommunity.mcp.annotation does not exist` | package moved | `org.springframework.ai.mcp.annotation` (see 3.4) |
| `WebFluxSseClientTransport package missing` | package moved + builder changed | new package + `new Builder(webClientBuilder)` (see 3.3) |
| Jackson 3 `JsonInclude` missing | annotation removed in Jackson 3 | keep Jackson 2 annotation (see 3.5) |
| Tools never executed from `LightAIClient.chat()` | `internalToolExecutionEnabled` default false | keep request flag true → `SpringAIEngine` manual loop (see 3.6) |
| Boot 4 start error: no `com.fasterxml.jackson.databind.ObjectMapper` bean | Boot 4 defaults to Jackson 3 | keep the `objectMapper()` fallback bean in `LightAiAutoConfiguration`, do not delete (see 3.7) |
| Agent replies with placeholder text, never does the task | `nextStepPrompt` made `final` again | remove `final`, let `initializeExecutionRecord(agentRequest)` inject the real request (see 3.8) |

> **Warning**: On Windows, `jar tf` and `javap` output CRLF line endings. When you filter/parse that output (e.g. in a script), always `split(/\r?\n/)` first; `line.endsWith('.class')` is always false on the raw CRLF text. Same for `javap` — `trimEnd()` each line before comparing signatures.

## 5. Build Notes

- Local reactor modules (`light-ai-core`, `light-ai-mcp-client`) must be `install`ed before dependent modules compile without `-am`; otherwise use `mvn compile -pl <module> -am`.
- `mvn deploy` to the private repo (jwzh) requires a prior full `mvn install` of all modules.