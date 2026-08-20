# MCP 动态管理界面 — 后端 MVP 接口设计

> 本文件包含最小可运行后端 API 层的设计说明和核心代码示例，用于构建 MCP 服务动态管理界面。

---

## 1. 设计概述

在 `light-ai` 现有框架之上，新建一个 **Spring Boot 管理平台**，通过调用 `McpServerManager` / `LightAIClient` 暴露 REST API，供前端管理界面调用。

**核心原则：后端只写薄胶水层，所有 MCP 逻辑复用 `light-ai-mcp-client` 已有实现。**

---

## 2. 项目结构

```
light-ai-management-api/               ← 新建模块
├── pom.xml
├── src/main/resources/
│   ├── application.yml                 ← 端口 8081，H2 持久化
│   └── schema.sql                      ← H2 建表
└── src/main/java/cn/lightr/ai/management/
    ├── McpManagementApplication.java   ← 启动类
    ├── config/
    │   ├── McpManagementAutoConfiguration.java   ← @PostConstruct 恢复服务器
    │   └── DataInitializerConfig.java
    ├── entity/
    │   └── McpServerConfig.java        ← JPA 实体（持久化服务器配置）
    ├── repository/
    │   └── McpServerConfigRepository.java
    ├── dto/
    │   ├── AddServerRequest.java       ← 添加服务器请求体
    │   ├── ServerDetailResponse.java   ← 服务器详情响应
    │   ├── ToolDetailResponse.java     ← 工具详情响应
    │   └── ChatRequest.java            ← AI 对话请求
    ├── service/
    │   ├── McpServerService.java       ← 核心：封装 McpServerManager + 持久化
    │   ├── McpToolService.java         ← 工具浏览与缓存
    │   └── ChatService.java            ← 动态注入 MCP 工具 → AI 对话
    └── controller/
        ├── McpServerController.java    ← 服务器 CRUD + 启停接口
        ├── McpToolController.java      ← 工具列表/详情接口
        └── ChatController.java         ← AI 对话接口（含流式）
```

---

## 3. POM 依赖（关键片段）

```xml
<!-- light-ai-management-api/pom.xml -->

<dependencies>
    <!-- Spring Boot WebFlux（支持 SSE 流式输出） -->
    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-webflux</artifactId>
    </dependency>

    <!-- Spring Data JPA（持久化服务器配置） -->
    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-data-jpa</artifactId>
    </dependency>

    <!-- H2 内存数据库（MVP 用，生产换 MySQL） -->
    <dependency>
        <groupId>com.h2database</groupId>
        <artifactId>h2</artifactId>
        <scope>runtime</scope>
    </dependency>

    <!-- 校验注解 -->
    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-validation</artifactId>
    </dependency>

    <!-- 引入 light-ai 核心依赖 -->
    <dependency>
        <groupId>cn.lightr.ai</groupId>
        <artifactId>light-ai-core</artifactId>
    </dependency>
    <dependency>
        <groupId>cn.lightr.ai</groupId>
        <artifactId>light-ai-mcp-client</artifactId>
    </dependency>

    <!-- Lombok -->
    <dependency>
        <groupId>org.projectlombok</groupId>
        <artifactId>lombok</artifactId>
        <optional>true</optional>
    </dependency>
</dependencies>
```

父 POM 需注册新模块：

```xml
<!-- light-ai/pom.xml → <modules> 中添加 -->
<module>light-ai-management-api</module>
```

---

## 4. 核心代码示例

### 4.1 实体层 — 持久化 MCP 服务器配置

```java
// entity/McpServerConfig.java

package cn.lightr.ai.management.entity;

import jakarta.persistence.*;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@Entity
@Table(name = "mcp_server_config", indexes = {
        @Index(name = "idx_server_name", columnList = "name", unique = true)
})
public class McpServerConfig {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 服务器名称（唯一标识） */
    @Column(name = "name", nullable = false, length = 100)
    private String name;

    /** 传输类型：STDIO / SSE / STREAMABLE_HTTP */
    @Enumerated(EnumType.STRING)
    @Column(name = "transport_type", nullable = false, length = 30)
    private TransportType transportType;

    /** 完整配置 JSON（包含 command/args/url/endpoint 等） */
    @Column(name = "config_json", nullable = false, columnDefinition = "TEXT")
    private String configJson;

    /** 是否启用 */
    @Column(name = "enabled", nullable = false)
    private boolean enabled = true;

    /** 创建/更新时间 */
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist  protected void onCreate() { createdAt = LocalDateTime.now(); updatedAt = LocalDateTime.now(); }
    @PreUpdate   protected void onUpdate() { updatedAt = LocalDateTime.now(); }

    public enum TransportType { STDIO, SSE, STREAMABLE_HTTP }
}
```

```java
// repository/McpServerConfigRepository.java

package cn.lightr.ai.management.repository;

import cn.lightr.ai.management.entity.McpServerConfig;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface McpServerConfigRepository extends JpaRepository<McpServerConfig, Long> {
    List<McpServerConfig> findByEnabledTrue();
    Optional<McpServerConfig> findByName(String name);
    boolean existsByName(String name);
}
```

---

### 4.2 DTO 层 — 请求/响应数据结构

```java
// dto/AddServerRequest.java — 添加服务器请求

package cn.lightr.ai.management.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import java.util.List;
import java.util.Map;

@Data
public class AddServerRequest {

    @NotBlank(message = "服务器名称不能为空")
    private String name;

    @NotNull(message = "传输类型不能为空")
    private TransportType transportType;

    private StdioConfig stdio;   // transportType=STDIO 时必填
    private SseConfig   sse;     // transportType=SSE 时必填
    private HttpConfig  http;    // transportType=STREAMABLE_HTTP 时必填

    private boolean autoStart = true;

    public enum TransportType { STDIO, SSE, STREAMABLE_HTTP }

    @Data
    public static class StdioConfig {
        @NotBlank(message = "command 不能为空")
        private String command;
        private List<String> args;
        private Map<String, String> env;
    }

    @Data
    public static class SseConfig {
        @NotBlank(message = "url 不能为空")
        private String url;
        private String sseEndpoint = "/sse";
    }

    @Data
    public static class HttpConfig {
        @NotBlank(message = "url 不能为空")
        private String url;
        private String endpoint = "/mcp";
    }
}
```

```java
// dto/ServerDetailResponse.java — 服务器详情响应

package cn.lightr.ai.management.dto;

import cn.lightr.ai.mcp.client.common.service.McpServerInfo;
import lombok.Data;
import java.util.List;

@Data
public class ServerDetailResponse {

    private String name;
    private String type;          // INITIALIZED / DYNAMIC
    private boolean connected;
    private boolean initialized;
    private boolean running;
    private int toolCount;
    private int resourceCount;
    private int promptCount;
    private List<String> tools;
    private Implementation serverInfo;
    private Capabilities capabilities;

    @Data public static class Implementation { private String name; private String version; }
    @Data public static class Capabilities   { private boolean canStart; private boolean canStop;
                                               private boolean canRestart; private boolean canRemove; }

    public static ServerDetailResponse from(McpServerInfo info) {
        ServerDetailResponse r = new ServerDetailResponse();
        r.setName(info.name());
        r.setType(info.type().name());
        r.setConnected(info.connected());
        r.setInitialized(info.initialized());
        r.setToolCount(info.toolCount());
        r.setResourceCount(info.resourceCount());
        r.setPromptCount(info.promptCount());
        r.setTools(info.tools());

        if (info.serverInfo() != null) {
            Implementation impl = new Implementation();
            impl.setName(info.serverInfo().name());
            impl.setVersion(info.serverInfo().version());
            r.setServerInfo(impl);
        }
        if (info.capabilities() != null) {
            Capabilities caps = new Capabilities();
            caps.setCanStart(info.capabilities().canStart());
            caps.setCanStop(info.capabilities().canStop());
            caps.setCanRestart(info.capabilities().canRestart());
            caps.setCanRemove(info.capabilities().canRemove());
            r.setCapabilities(caps);
        }
        r.setRunning(info.capabilities() != null && info.capabilities().canStop());
        return r;
    }
}
```

```java
// dto/ToolDetailResponse.java — 工具详情响应

package cn.lightr.ai.management.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;
import java.util.List;
import java.util.Map;

@Data
public class ToolDetailResponse {
    private String serverName;
    private String name;
    private String description;
    private Map<String, Object> inputSchema;
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private List<String> required;

    public static ToolDetailResponse from(String serverName, McpSchema.Tool tool) {
        // ...
    }
}
```

```java
// dto/ChatRequest.java — AI 对话请求

package cn.lightr.ai.management.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import java.util.List;

@Data
public class ChatRequest {
    @NotBlank(message = "providerId 不能为空")
    private String providerId;          // AI Provider ID

    @NotBlank(message = "消息不能为空")
    private String message;             // 用户消息

    private List<String> selectedServers; // 选中的 MCP 服务器（空=全部）
    private String systemPrompt;          // 可选系统提示词
    private String model;                 // 可选模型名
    private Double temperature;           // 可选温度
}
```

---

### 4.3 Service 层 — 核心业务逻辑

```java
// service/McpServerService.java — 服务器管理核心

package cn.lightr.ai.management.service;

import cn.lightr.ai.mcp.client.common.service.McpServerManager;
import cn.lightr.ai.mcp.client.common.service.McpServerManager;
import cn.lightr.ai.management.dto.*;
import cn.lightr.ai.management.entity.McpServerConfig;
import cn.lightr.ai.management.repository.McpServerConfigRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.modelcontextprotocol.client.transport.*;
import io.modelcontextprotocol.json.jackson.JacksonMcpJsonMapper;
import io.modelcontextprotocol.spec.McpClientTransport;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class McpServerService {

    // 注入框架已有的核心 Bean
    private final McpServerManager serverManager;
    private final McpServerConfigRepository configRepository;
    private final ObjectMapper objectMapper;

    // 注意：McpServerInfoService 只遍历启动时快照的 client 列表，
    // 动态添加的服务器不会出现在 getAllServerInfo() 中。
    // 因此这里绕过它，直接用 McpServerManager 获取实时数据。

    // ---- 查询 ----

    public List<ServerDetailResponse> getAllServers() {
        return serverManager.getAllSyncClients().stream()
                .filter(io.modelcontextprotocol.client.McpSyncClient::isInitialized)
                .map(client -> buildServerInfo(extractServerName(client), client))
                .toList();
    }

    public Optional<ServerDetailResponse> getServer(String name) {
        io.modelcontextprotocol.client.McpSyncClient client = serverManager.getSyncClient(name);
        if (client == null || !client.isInitialized()) return Optional.empty();
        return Optional.of(buildServerInfo(name, client));
    }

    public int getServerCount() {
        return (int) serverManager.getAllSyncClients().stream()
                .filter(io.modelcontextprotocol.client.McpSyncClient::isInitialized)
                .count();
    }

    public int getTotalToolCount() {
        return getAllServers().stream().mapToInt(ServerDetailResponse::getToolCount).sum();
    }

    // ---- 操作 ----

    public ServerDetailResponse addServer(AddServerRequest request) {
        String name = request.getName();

        // 3. addServer 失败统一返回 false，无法区分"重名"和"连接失败"
        //    业务层先查 isServerExists 给出明确提示，再捕获连接异常
        if (serverManager.isServerExists(name)) {
            throw new IllegalArgumentException("服务器 '" + name + "' 已存在，请更换名称");
        }

        // 构建 transport 工厂
        McpServerManager.TransportFactory factory = buildTransportFactory(request);

        // 调用框架已有方法添加（自动初始化）
        // addServer 内部对已存在名称直接 return false，不会抛异常；
        // 连接失败才会抛异常，便于我们区分错误类型
        boolean added = serverManager.addServer(name, factory);
        if (!added) {
            throw new IllegalStateException("添加服务器失败: " + name + "（可能已被其他请求并发添加）");
        }

        // 持久化配置到数据库
        saveConfig(request);
        log.info("Added MCP server: {} ({})", name, request.getTransportType());

        return getServer(name).orElseThrow();
    }

    public boolean removeServer(String name) {
        boolean removed = serverManager.removeServer(name);
        if (removed) {
            configRepository.findByName(name).ifPresent(configRepository::delete);
        }
        return removed;
    }

    public boolean startServer(String name) { return serverManager.startServer(name); }
    public boolean stopServer(String name)  { return serverManager.stopServer(name); }
    public boolean restartServer(String name) { return serverManager.restartServer(name); }

    // ---- 持久化恢复（启动时调用） ----

    public void restoreAllFromDatabase() {
        List<McpServerConfig> configs = configRepository.findByEnabledTrue();
        log.info("Restoring {} MCP server(s) from database", configs.size());

        for (McpServerConfig config : configs) {
            try {
                if (serverManager.isServerExists(config.getName())) {
                    log.warn("Server '{}' already exists, skip", config.getName());
                    continue;
                }
                AddServerRequest req = objectMapper.readValue(config.getConfigJson(), AddServerRequest.class);
                McpServerManager.TransportFactory factory = buildTransportFactory(req);
                serverManager.addServer(config.getName(), factory);
                log.info("Restored: {} ({})", config.getName(), config.getTransportType());
            } catch (Exception e) {
                log.error("Failed to restore: " + config.getName(), e);
            }
        }
    }

    // ---- 提供给 ChatService 使用的底层客户端 ----

    public Optional<io.modelcontextprotocol.client.McpSyncClient> getSyncClient(String name) {
        return Optional.ofNullable(serverManager.getSyncClient(name));
    }

    public List<io.modelcontextprotocol.client.McpSyncClient> getAllConnectedSyncClients() {
        return serverManager.getAllSyncClients().stream()
                .filter(io.modelcontextprotocol.client.McpSyncClient::isInitialized)
                .toList();
    }

    // ---- 内部：从 McpSyncClient 构建 ServerDetailResponse ----

    private ServerDetailResponse buildServerInfo(String serverName, io.modelcontextprotocol.client.McpSyncClient client) {
        try {
            boolean initialized = client.isInitialized();

            // 获取工具/资源/提示词数量
            int toolCount = 0, resourceCount = 0, promptCount = 0;
            List<String> toolNames = List.of();
            if (initialized) {
                try {
                    McpSchema.ListToolsResult toolsResult = client.listTools();
                    if (toolsResult != null && toolsResult.tools() != null) {
                        toolCount = toolsResult.tools().size();
                        toolNames = toolsResult.tools().stream().map(McpSchema.Tool::name).toList();
                    }
                } catch (Exception e) { log.warn("Failed to list tools for {}: {}", serverName, e.getMessage()); }

                try {
                    McpSchema.ListResourcesResult resResult = client.listResources();
                    resourceCount = resResult != null && resResult.resources() != null ? resResult.resources().size() : 0;
                } catch (Exception e) { /* ignore */ }

                try {
                    McpSchema.ListPromptsResult promptsResult = client.listPrompts();
                    promptCount = promptsResult != null && promptsResult.prompts() != null ? promptsResult.prompts().size() : 0;
                } catch (Exception e) { /* ignore */ }
            }

            // 服务器实现信息
            McpSchema.Implementation serverImpl = null;
            try { serverImpl = client.getServerInfo(); } catch (Exception e) { /* ignore */ }

            McpServerInfo.ServerImplementation implInfo = serverImpl != null
                    ? new McpServerInfo.ServerImplementation(serverImpl.name(), serverImpl.version())
                    : new McpServerInfo.ServerImplementation("Unknown", "Unknown");

            // 服务器类型和能力
            McpServerInfo.ServerType serverType = serverManager.getServerType(serverName);
            boolean isRunning = serverManager.isServerRunning(serverName);
            McpServerInfo.ServerCapabilities capabilities = serverType == McpServerInfo.ServerType.DYNAMIC
                    ? McpServerInfo.ServerCapabilities.forDynamicServer(isRunning)
                    : McpServerInfo.ServerCapabilities.forInitializedServer(isRunning);

            return new ServerDetailResponse(
                    serverName, serverType.name(), initialized, initialized,
                    toolCount, resourceCount, promptCount, toolNames, implInfo, capabilities
            );
        } catch (Exception e) {
            log.error("Failed to build server info for " + serverName, e);
            return new ServerDetailResponse(
                    serverName, "INITIALIZED", false, false,
                    0, 0, 0, List.of(),
                    new McpServerInfo.ServerImplementation("Error", "Error"),
                    new McpServerInfo.ServerCapabilities(false, false, false, false)
            );
        }
    }

    private String extractServerName(io.modelcontextprotocol.client.McpSyncClient client) {
        try {
            McpSchema.Implementation info = client.getClientInfo();
            if (info != null && info.name() != null) {
                String name = info.name();
                int idx = name.lastIndexOf(" - ");
                return idx > 0 ? name.substring(idx + 3) : name;
            }
        } catch (Exception e) { log.warn("Failed to extract server name", e); }
        return "Unknown";
    }

    // ---- Transport 工厂构建（三种传输类型） ----

    private McpServerManager.TransportFactory buildTransportFactory(AddServerRequest request) {
        return switch (request.getTransportType()) {
            case STDIO          -> buildStdioFactory(request.getStdio());
            case SSE            -> buildSseFactory(request.getSse());
            case STREAMABLE_HTTP -> buildHttpFactory(request.getHttp());
        };
    }

    private McpServerManager.TransportFactory buildStdioFactory(AddServerRequest.StdioConfig stdio) {
        ServerParameters params = ServerParameters.builder(stdio.getCommand())
                .args(stdio.getArgs() != null ? stdio.getArgs() : List.of())
                .env(stdio.getEnv() != null ? stdio.getEnv() : Map.of())
                .build();
        return () -> new StdioClientTransport(params, new JacksonMcpJsonMapper(new ObjectMapper()));
    }

    private McpServerManager.TransportFactory buildSseFactory(AddServerRequest.SseConfig sse) {
        String endpoint = (sse.getSseEndpoint() == null || sse.getSseEndpoint().isBlank()) ? "/sse" : sse.getSseEndpoint();
        return () -> createSseTransport(sse.getUrl(), endpoint);
    }

    private McpServerManager.TransportFactory buildHttpFactory(AddServerRequest.HttpConfig http) {
        String endpoint = (http.getEndpoint() == null || http.getEndpoint().isBlank()) ? "/mcp" : http.getEndpoint();
        return () -> createStreamableHttpTransport(http.getUrl(), endpoint);
    }

    // ---- WebFlux Transport 反射构建（与 McpServerManager 保持一致） ----

    private McpClientTransport createSseTransport(String baseUrl, String sseEndpoint) {
        try {
            Class<?> transportClass = Class.forName("io.modelcontextprotocol.client.transport.WebFluxSseClientTransport");
            Class<?> webClientClass = Class.forName("org.springframework.web.reactive.function.client.WebClient");
            Class<?> builderClass = Class.forName("org.springframework.web.reactive.function.client.WebClient$Builder");

            Object wcBuilder = webClientClass.getMethod("builder").invoke(null);
            wcBuilder = builderClass.getMethod("baseUrl", String.class).invoke(wcBuilder, baseUrl);

            Object tBuilder = transportClass.getMethod("builder", builderClass).invoke(null, wcBuilder);
            tBuilder = tBuilder.getClass().getMethod("sseEndpoint", String.class).invoke(tBuilder, sseEndpoint);
            tBuilder = tBuilder.getClass().getMethod("jsonMapper", Class.forName("io.modelcontextprotocol.json.McpJsonMapper"))
                    .invoke(tBuilder, new JacksonMcpJsonMapper(new ObjectMapper()));

            return (McpClientTransport) tBuilder.getClass().getMethod("build").invoke(tBuilder);
        } catch (Exception e) {
            throw new RuntimeException("创建 SSE Transport 失败: " + e.getMessage(), e);
        }
    }

    private McpClientTransport createStreamableHttpTransport(String baseUrl, String endpoint) {
        try {
            Class<?> transportClass = Class.forName("io.modelcontextprotocol.client.transport.WebClientStreamableHttpTransport");
            Class<?> webClientClass = Class.forName("org.springframework.web.reactive.function.client.WebClient");
            Class<?> builderClass = Class.forName("org.springframework.web.reactive.function.client.WebClient$Builder");

            Object wcBuilder = webClientClass.getMethod("builder").invoke(null);
            wcBuilder = builderClass.getMethod("baseUrl", String.class).invoke(wcBuilder, baseUrl);

            Object tBuilder = transportClass.getMethod("builder", builderClass).invoke(null, wcBuilder);
            tBuilder = tBuilder.getClass().getMethod("endpoint", String.class).invoke(tBuilder, endpoint);
            tBuilder = tBuilder.getClass().getMethod("jsonMapper", Class.forName("io.modelcontextprotocol.json.McpJsonMapper"))
                    .invoke(tBuilder, new JacksonMcpJsonMapper(new ObjectMapper()));

            return (McpClientTransport) tBuilder.getClass().getMethod("build").invoke(tBuilder);
        } catch (Exception e) {
            throw new RuntimeException("创建 Streamable HTTP Transport 失败: " + e.getMessage(), e);
        }
    }

    private void saveConfig(AddServerRequest request) {
        try {
            McpServerConfig config = new McpServerConfig();
            config.setName(request.getName());
            config.setTransportType(McpServerConfig.TransportType.valueOf(request.getTransportType().name()));
            config.setConfigJson(objectMapper.writeValueAsString(request));
            config.setEnabled(true);
            configRepository.save(config);
        } catch (Exception e) {
            log.error("Failed to save config: " + request.getName(), e);
        }
    }
}
```

```java
// service/ChatService.java — 动态注入 MCP 工具 + AI 对话

package cn.lightr.ai.management.service;

import cn.lightr.ai.core.client.ChatRequest;
import cn.lightr.ai.core.client.LightAIClient;
import cn.lightr.ai.core.message.ChatMessage;
import cn.lightr.ai.core.message.ReqMessage;
import cn.lightr.ai.management.dto.ChatRequest as ChatRequestDTO;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.spec.McpSchema;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.stereotype.Service;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class ChatService {

    private final LightAIClient aiClient;
    private final McpServerService serverService;
    private final ObjectMapper objectMapper;

    // 非流式对话
    public String chat(ChatRequestDTO request) {
        ChatRequest aiRequest = buildChatRequest(request);
        return aiClient.chat(aiRequest)
                .map(ChatMessage::getContent)
                .block();
    }

    private ChatRequest buildChatRequest(ChatRequestDTO request) {
        List<ToolCallback> toolCallbacks = resolveToolCallbacks(request);

        ChatRequest.ChatRequestBuilder builder = ChatRequest.builder()
                .providerId(request.getProviderId())
                .messages(buildMessages(request))
                .toolCallbacks(toolCallbacks);

        if (request.getModel() != null)       builder.model(request.getModel());
        if (request.getTemperature() != null)  builder.temperature(request.getTemperature());

        return builder.build();
    }

    private List<ReqMessage> buildMessages(ChatRequestDTO request) {
        List<ReqMessage> messages = new ArrayList<>();
        if (request.getSystemPrompt() != null && !request.getSystemPrompt().isBlank()) {
            messages.add(ReqMessage.system(request.getSystemPrompt()));
        }
        messages.add(ReqMessage.user(request.getMessage()));
        return messages;
    }

    /**
     * 核心：解析选中的 MCP 服务器 → 获取工具列表 → 转为 ToolCallback
     */
    private List<ToolCallback> resolveToolCallbacks(ChatRequestDTO request) {
        List<String> selectedServers = request.getSelectedServers();

        // 获取对应服务器的 MCP 客户端
        List<McpSyncClient> clients = (selectedServers == null || selectedServers.isEmpty())
                ? serverService.getAllConnectedSyncClients()
                : selectedServers.stream()
                        .map(serverService::getSyncClient)
                        .filter(Optional::isPresent)
                        .map(Optional::get)
                        .filter(McpSyncClient::isInitialized)
                        .toList();

        // 每个 client.listTools() → 转为 ToolCallback
        List<ToolCallback> callbacks = new ArrayList<>();
        for (McpSyncClient client : clients) {
            try {
                McpSchema.ListToolsResult result = client.listTools();
                if (result != null && result.tools() != null) {
                    for (McpSchema.Tool tool : result.tools()) {
                        callbacks.add(createToolCallback(client, tool));
                    }
                }
            } catch (Exception e) {
                log.warn("Failed to list tools: {}", e.getMessage());
            }
        }
        log.info("Resolved {} MCP tool(s) from {} client(s)", callbacks.size(), clients.size());
        return callbacks;
    }

    /**
     * 为单个 MCP Tool 创建 ToolCallback
     * 使用 Spring AI MCP 提供的 McpToolCallbackProvider.McpSyncToolCallback
     */
    private ToolCallback createToolCallback(McpSyncClient client, McpSchema.Tool tool) {
        return new org.springframework.ai.mcp.McpToolCallbackProvider.McpSyncToolCallback(
                client,
                tool.name(),
                tool.description(),
                tool.inputSchema(),
                objectMapper
        );
    }
}
```

---

### 4.4 Controller 层 — REST API

```java
// controller/McpServerController.java — 服务器 CRUD + 启停

package cn.lightr.ai.management.controller;

import cn.lightr.ai.management.dto.*;
import cn.lightr.ai.management.service.McpServerService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/mcp/servers")
@RequiredArgsConstructor
public class McpServerController {

    private final McpServerService serverService;

    /** 获取所有服务器列表 */
    @GetMapping
    public ResponseEntity<List<ServerDetailResponse>> listServers() {
        return ResponseEntity.ok(serverService.getAllServers());
    }

    /** 获取单个服务器详情 */
    @GetMapping("/{name}")
    public ResponseEntity<ServerDetailResponse> getServer(@PathVariable String name) {
        return serverService.getServer(name)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /** 添加新的 MCP 服务器 */
    @PostMapping
    public ResponseEntity<ServerDetailResponse> addServer(@Valid @RequestBody AddServerRequest request) {
        ServerDetailResponse result = serverService.addServer(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(result);
    }

    /** 移除 MCP 服务器 */
    @DeleteMapping("/{name}")
    public ResponseEntity<Void> removeServer(@PathVariable String name) {
        boolean removed = serverService.removeServer(name);
        return removed ? ResponseEntity.noContent().build()
                : ResponseEntity.notFound().build();
    }

    /** 启动服务器（仅 DYNAMIC 类型） */
    @PostMapping("/{name}/start")
    public ResponseEntity<Map<String, Object>> startServer(@PathVariable String name) {
        boolean started = serverService.startServer(name);
        return ResponseEntity.ok(Map.of(
                "name", name, "started", started,
                "running", serverService.getServer(name).map(s -> s.isRunning()).orElse(false)
        ));
    }

    /** 停止服务器（仅 DYNAMIC 类型） */
    @PostMapping("/{name}/stop")
    public ResponseEntity<Map<String, Object>> stopServer(@PathVariable String name) {
        boolean stopped = serverService.stopServer(name);
        return ResponseEntity.ok(Map.of(
                "name", name, "stopped", stopped,
                "running", serverService.getServer(name).map(s -> s.isRunning()).orElse(false)
        ));
    }

    /** 重启服务器 */
    @PostMapping("/{name}/restart")
    public ResponseEntity<Map<String, Object>> restartServer(@PathVariable String name) {
        boolean restarted = serverService.restartServer(name);
        return ResponseEntity.ok(Map.of(
                "name", name, "restarted", restarted,
                "running", serverService.getServer(name).map(s -> s.isRunning()).orElse(false)
        ));
    }

    /** 统计信息 */
    @GetMapping("/stats")
    public ResponseEntity<Map<String, Object>> getStats() {
        return ResponseEntity.ok(Map.of(
                "serverCount", serverService.getServerCount(),
                "totalTools", serverService.getTotalToolCount()
        ));
    }
}
```

```java
// controller/McpToolController.java — 工具浏览接口

package cn.lightr.ai.management.controller;

import cn.lightr.ai.management.dto.ToolDetailResponse;
import cn.lightr.ai.management.service.McpToolService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/mcp/tools")
@RequiredArgsConstructor
public class McpToolController {

    private final McpToolService toolService;

    /** 所有工具（扁平列表） */
    @GetMapping
    public ResponseEntity<List<ToolDetailResponse>> listAllTools() {
        return ResponseEntity.ok(toolService.getAllTools());
    }

    /** 按服务器分组 */
    @GetMapping("/by-server")
    public ResponseEntity<Map<String, List<ToolDetailResponse>>> listToolsByServer() {
        return ResponseEntity.ok(toolService.getToolsGroupedByServer());
    }

    /** 指定服务器的工具 */
    @GetMapping("/server/{serverName}")
    public ResponseEntity<List<ToolDetailResponse>> listToolsByServer(@PathVariable String serverName) {
        return ResponseEntity.ok(toolService.getToolsByServer(serverName));
    }

    /** 所有工具名称（前端多选用） */
    @GetMapping("/names")
    public ResponseEntity<List<String>> getAllToolNames() {
        return ResponseEntity.ok(toolService.getAllToolNames());
    }
}
```

```java
// controller/ChatController.java — AI 对话接口

package cn.lightr.ai.management.controller;

import cn.lightr.ai.management.dto.ChatRequest;
import cn.lightr.ai.management.service.ChatService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;
import jakarta.validation.Valid;
import java.time.Duration;
import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/mcp/chat")
@RequiredArgsConstructor
public class ChatController {

    private final ChatService chatService;
    private final ObjectMapper objectMapper;

    /** 非流式对话 */
    @PostMapping
    public ResponseEntity<Map<String, Object>> chat(@Valid @RequestBody ChatRequest request) {
        String response = chatService.chat(request);
        return ResponseEntity.ok(Map.of(
                "providerId", request.getProviderId(),
                "message", request.getMessage(),
                "response", response,
                "selectedServers", request.getSelectedServers() != null ? request.getSelectedServers() : List.of()
        ));
    }

    /** 流式对话（SSE） */
    @PostMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<String>> chatStream(@Valid @RequestBody ChatRequest request) {
        return Flux.create(sink -> {
            try {
                String fullResponse = chatService.chat(request);
                for (char c : fullResponse.toCharArray()) {
                    sink.next(ServerSentEvent.builder(toJson(Map.of(
                            "type", "chunk", "content", String.valueOf(c), "delta", String.valueOf(c)
                    ))).build());
                }
                sink.next(ServerSentEvent.builder(toJson(Map.of(
                        "type", "done", "fullResponse", fullResponse, "providerId", request.getProviderId()
                ))).build());
                sink.complete();
            } catch (Exception e) {
                sink.next(ServerSentEvent.builder(toJson(Map.of(
                        "type", "error", "message", e.getMessage()
                ))).build());
                sink.error(e);
            }
        }).delayElements(Duration.ofMillis(20));
    }

    /** 可用 Provider 列表 */
    @GetMapping("/providers")
    public ResponseEntity<List<String>> getProviders() {
        return ResponseEntity.ok(List.of("openai", "zhipu", "anthropic", "custom"));
    }

    private String toJson(Map<String, Object> data) {
        try { return objectMapper.writeValueAsString(data); }
        catch (Exception e) { return "{\"type\":\"error\"}"; }
    }
}
```

---

### 4.5 启动恢复配置

```java
// config/McpManagementAutoConfiguration.java

package cn.lightr.ai.management.config;

import cn.lightr.ai.management.service.McpServerService;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;

@Slf4j
@AutoConfiguration
@ConditionalOnClass(name = "cn.lightr.ai.mcp.client.common.service.McpServerManager")
@ConditionalOnProperty(prefix = "lightr.ai.management", name = "enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
public class McpManagementAutoConfiguration {

    private final ObjectMapper objectMapper;
    private final McpServerService serverService;

    /** 启动时从数据库恢复已保存的服务器连接 */
    @PostConstruct
    public void restoreServersFromDatabase() {
        log.info("Restoring MCP servers from database...");
        serverService.restoreAllFromDatabase();
    }
}
```

---

## 5. 配置文件

```yaml
# src/main/resources/application.yml

server:
  port: 8081

spring:
  application:
    name: mcp-management-api
  datasource:
    url: jdbc:h2:file:./data/mcp-management;AUTO_SERVER=TRUE
    username: sa
    password:
    driver-class-name: org.h2.Driver
  jpa:
    hibernate:
      ddl-auto: validate     # 建表由 schema.sql 控制，Hibernate 只做验证
    properties:
      hibernate:
        dialect: org.hibernate.dialect.H2Dialect
  h2:
    console:
      enabled: true
      path: /h2-console      # 调试用：http://localhost:8081/h2-console

lightr:
  ai:
    mcp:
      client:
        enabled: true
        type: SYNC
        name: mcp-management
        version: 1.0.0
        request-timeout: 30s
        initialized: true
        toolcallback:
          enabled: true
```

```sql
-- src/main/resources/schema.sql

CREATE TABLE IF NOT EXISTS mcp_server_config (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    name          VARCHAR(100) NOT NULL UNIQUE,
    transport_type VARCHAR(30) NOT NULL,
    config_json   TEXT NOT NULL,
    enabled       BOOLEAN NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMP NOT NULL,
    updated_at    TIMESTAMP NOT NULL
);

CREATE INDEX idx_server_name ON mcp_server_config(name);
```

---

## 6. API 接口清单

| Method | URL | 说明 |
|--------|-----|------|
| `GET`    | `/api/mcp/servers` | 所有服务器列表（含状态、工具数） |
| `GET`    | `/api/mcp/servers/{name}` | 单个服务器详情 |
| `POST`   | `/api/mcp/servers` | 添加新服务器 |
| `DELETE` | `/api/mcp/servers/{name}` | 移除服务器 |
| `POST`   | `/api/mcp/servers/{name}/start` | 启动（DYNAMIC 类型） |
| `POST`   | `/api/mcp/servers/{name}/stop` | 停止（DYNAMIC 类型） |
| `POST`   | `/api/mcp/servers/{name}/restart` | 重启 |
| `GET`    | `/api/mcp/servers/stats` | 统计（服务器数、工具总数） |
| `GET`    | `/api/mcp/tools` | 所有工具（扁平） |
| `GET`    | `/api/mcp/tools/by-server` | 按服务器分组 |
| `GET`    | `/api/mcp/tools/server/{name}` | 指定服务器工具 |
| `GET`    | `/api/mcp/tools/names` | 工具名称列表（前端多选用） |
| `POST`   | `/api/mcp/chat` | AI 对话（非流式） |
| `POST`   | `/api/mcp/chat/stream` | AI 对话（SSE 流式） |
| `GET`    | `/api/mcp/chat/providers` | 可用 AI Provider 列表 |

---

## 7. 接口调用示例

### 7.1 添加 STDIO 服务器

```bash
curl -X POST http://localhost:8081/api/mcp/servers \
  -H "Content-Type: application/json" \
  -d '{
    "name": "filesystem",
    "transportType": "STDIO",
    "stdio": {
      "command": "npx",
      "args": ["-y", "@modelcontextprotocol/server-filesystem", "/tmp"],
      "env": {"DEBUG": "true"}
    },
    "autoStart": true
  }'
```

### 7.2 添加 SSE 服务器

```bash
curl -X POST http://localhost:8081/api/mcp/servers \
  -H "Content-Type: application/json" \
  -d '{
    "name": "remote-mcp",
    "transportType": "SSE",
    "sse": {
      "url": "http://localhost:8080",
      "sseEndpoint": "/sse"
    }
  }'
```

### 7.3 添加 Streamable HTTP 服务器

```bash
curl -X POST http://localhost:8081/api/mcp/servers \
  -H "Content-Type: application/json" \
  -d '{
    "name": "http-mcp",
    "transportType": "STREAMABLE_HTTP",
    "http": {
      "url": "http://localhost:8083",
      "endpoint": "/mcp"
    }
  }'
```

### 7.4 查看所有服务器

```bash
curl http://localhost:8081/api/mcp/servers
```

### 7.5 查看所有工具

```bash
curl http://localhost:8081/api/mcp/tools/by-server
```

### 7.6 调用 AI 对话（注入全部 MCP 工具）

```bash
curl -X POST http://localhost:8081/api/mcp/chat \
  -H "Content-Type: application/json" \
  -d '{
    "providerId": "openai",
    "message": "读取 /tmp 目录下的文件列表",
    "selectedServers": ["filesystem"]
  }'
```

### 7.7 流式对话

```bash
curl -X POST http://localhost:8081/api/mcp/chat/stream \
  -H "Content-Type: application/json" \
  -d '{
    "providerId": "openai",
    "message": "分析一下当前项目的结构"
  }'
```

---

## 8. 关键设计说明

### 8.1 为什么用 `AddServerRequest` 而不是直接传 `configJson`？

前端按传输类型展示不同的表单字段（stdio 需要 command/args，sse 需要 url/endpoint），`AddServerRequest` 用 `@Valid` 做字段级校验，按类型做条件必填校验，比传裸 JSON 更友好。

### 8.2 INITIALIZED vs DYNAMIC 的区别

| 类型 | 来源 | 支持的操作 |
|------|------|-----------|
| `INITIALIZED` | `application.yml` 配置加载 | restart / remove（不支持 stop→start，MCP SDK 限制 transport 不可重建） |
| `DYNAMIC` | 通过 `POST /api/mcp/servers` 动态添加 | 完整生命周期：start / stop / restart / remove |

前端界面应根据 `capabilities` 字段动态展示可用操作按钮。

### 8.3 WebFlux Transport 反射构建

`McpServerManager` 内部已使用反射创建 `WebFluxSseClientTransport` / `WebClientStreamableHttpTransport`，本模块保持一致。原因是 MCP SDK 0.17.0 中这些类不在公开 API 包路径下，直接 import 可能因版本变化失效，反射是更稳定的方案。

### 8.4 持久化策略

MVP 用 H2 file 模式（`jdbc:h2:file:./data/mcp-management`），数据持久化在本地文件。生产环境替换为 MySQL 只需改 `application.yml` 的 datasource 配置，JPA entity 不变。

### 8.5 工具 Schema 的获取时机

`McpToolService` 直接调用 `McpServerManager.getAllSyncClients()` 遍历实时连接的客户端，通过 `client.listTools()` 获取工具详情。这种方式绕过了 `McpServerInfoService`（该服务只遍历启动时快照的 client 列表，动态添加的服务器不会出现在其中）。

### 8.6 客户端模式选择：固定 SYNC

**当前代码固定使用 `SYNC` 模式**，原因如下：

`McpServerManager.createAsyncClient()` 构造 `McpSchema.Implementation` 时只传了 2 个参数（`name, version`），而 `createSyncClient()` 传了 3 个参数（`connectedClientName, serverName, version`）。这导致 ASYNC 模式下 `extractServerName()` 无法从 `"mcp-client - serverName"` 格式中正确解析出 `serverName`，返回的服务器名称始终为 `"Unknown"`。

```java
// SYNC（正确）— 3 个参数
McpSchema.Implementation clientInfo = new McpSchema.Implementation(
        connectedClientName(commonProperties.getName(), serverName),  // ← "mcp-client - serverName"
        serverName,
        commonProperties.getVersion()
);

// ASYNC（BUG）— 缺第 2 个参数 serverName
McpSchema.Implementation clientInfo = new McpSchema.Implementation(
        connectedClientName(commonProperties.getName(), serverName),
        commonProperties.getVersion()  // ← 这里少传了一个参数
);
```

> **建议向上游提交 issue**：修复 `createAsyncClient()` 中的 `Implementation` 构造参数，使其与 `createSyncClient()` 一致。

### 8.7 addServer 错误处理

`McpServerManager.addServer()` 在"服务器名已存在"时直接 `return false`，不抛异常；只有在 transport 创建/连接失败时才抛异常。业务层的处理策略：

```java
// 1. 先查重名 → 给出明确提示
if (serverManager.isServerExists(name)) {
    throw new IllegalArgumentException("服务器 '" + name + "' 已存在，请更换名称");
}

// 2. 调用 addServer → 连接异常会直接抛出，可被上层捕获
boolean added = serverManager.addServer(name, factory);
if (!added) {
    // 理论上不会走到这里（已通过 isServerExists 排除了重名情况）
    throw new IllegalStateException("添加服务器失败（可能被并发请求抢先添加）");
}
```

这样前端可以区分两种错误：
- `400 Bad Request` — 名称重复
- `500 Internal Server Error` — 连接失败

---

## 9. 部署启动步骤

```bash
# 1. 确保父 POM 已注册模块
# 在 light-ai/pom.xml 的 <modules> 中添加：
#   <module>light-ai-management-api</module>

# 2. 构建
cd E:/Code/Study/light-ai
mvn clean install -DskipTests

# 3. 启动
cd light-ai-management-api
mvn spring-boot:run

# 4. 访问
# API 文档：http://localhost:8081
# H2 控制台：http://localhost:8081/h2-console
#   用户名：sa，密码：空
```
