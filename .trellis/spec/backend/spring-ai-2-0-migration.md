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

## 4. Common Mistakes (2.0 upgrade)

| Symptom | Cause | Fix |
|---|---|---|
| `找不到符号 fromValue` | 2.0 removed `MessageType.fromValue` | stream match by `getValue()` (see 3.1) |
| `McpSyncClientCustomizer 未找到` | removed in 2.0 | `McpClientCustomizer<McpClient.SyncSpec>` (see 3.2) |
| `package org.springaicommunity.mcp.annotation does not exist` | package moved | `org.springframework.ai.mcp.annotation` (see 3.4) |
| `WebFluxSseClientTransport package missing` | package moved + builder changed | new package + `new Builder(webClientBuilder)` (see 3.3) |
| Jackson 3 `JsonInclude` missing | annotation removed in Jackson 3 | keep Jackson 2 annotation (see 3.5) |

## 5. Build Notes

- Local reactor modules (`light-ai-core`, `light-ai-mcp-client`) must be `install`ed before dependent modules compile without `-am`; otherwise use `mvn compile -pl <module> -am`.
- `mvn deploy` to the private repo (jwzh) requires a prior full `mvn install` of all modules.
