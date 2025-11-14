
# Cherry Studio 完整 Java 代码实现

本文档提供 Cherry Studio 核心架构从 TypeScript 到 Java 的完整代码转换。

---

## 目录

1. [核心配置类](#1-核心配置类)
2. [Provider 相关类](#2-provider-相关类)
3. [消息和对话类](#3-消息和对话类)
4. [工具调用类](#4-工具调用类)
5. [中间件系统](#5-中间件系统)
6. [客户端实现](#6-客户端实现)
7. [MCP 集成](#7-mcp-集成)
8. [知识库实现](#8-知识库实现)
9. [完整示例](#9-完整示例)

---

## 1. 核心配置类

### 1.1 ProviderConfig.java

```java
package com.cherry.ai.core.config;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;
import java.util.HashMap;

/**
 * Provider 配置类
 * 对应 TypeScript 的 ProviderConfig 接口
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ProviderConfig {

    /**
     * Provider 的唯一标识符
     */
    @JsonProperty("id")
    private String id;

    /**
     * Provider 类型 (openai, anthropic, gemini 等)
     */
    @JsonProperty("type")
    private String type;

    /**
     * Provider 显示名称
     */
    @JsonProperty("name")
    private String name;

    /**
     * API 基础 URL
     */
    @JsonProperty("baseUrl")
    private String baseUrl;

    /**
     * API Key
     */
    @JsonProperty("apiKey")
    private String apiKey;

    /**
     * 默认模型
     */
    @JsonProperty("model")
    private String model;

    /**
     * 是否启用
     */
    @JsonProperty("enabled")
    @Builder.Default
    private Boolean enabled = true;

    /**
     * Provider 别名列表
     */
    @JsonProperty("aliases")
    private java.util.List<String> aliases;

    /**
     * 自定义头部
     */
    @JsonProperty("headers")
    private Map<String, String> headers;

    /**
     * 额外配置参数
     */
    @JsonProperty("extra")
    private Map<String, Object> extra;

    /**
     * 超时时间(毫秒)
     */
    @JsonProperty("timeout")
    @Builder.Default
    private Integer timeout = 60000;

    /**
     * 最大重试次数
     */
    @JsonProperty("maxRetries")
    @Builder.Default
    private Integer maxRetries = 3;

    /**
     * 是否支持流式响应
     */
    @JsonProperty("stream")
    @Builder.Default
    private Boolean stream = true;

    /**
     * 是否支持函数调用
     */
    @JsonProperty("functions")
    @Builder.Default
    private Boolean functions = true;

    /**
     * 是否支持视觉(图片输入)
     */
    @JsonProperty("vision")
    @Builder.Default
    private Boolean vision = false;

    /**
     * 代理配置
     */
    @JsonProperty("proxy")
    private ProxyConfig proxy;

    /**
     * 速率限制配置
     */
    @JsonProperty("rateLimit")
    private RateLimitConfig rateLimit;

    /**
     * 获取或初始化 headers
     */
    public Map<String, String> getHeaders() {
        if (headers == null) {
            headers = new HashMap<>();
        }
        return headers;
    }

    /**
     * 获取或初始化 extra
     */
    public Map<String, Object> getExtra() {
        if (extra == null) {
            extra = new HashMap<>();
        }
        return extra;
    }

    /**
     * 添加自定义头部
     */
    public void addHeader(String key, String value) {
        getHeaders().put(key, value);
    }

    /**
     * 添加额外参数
     */
    public void addExtra(String key, Object value) {
        getExtra().put(key, value);
    }

    /**
     * 验证配置是否有效
     */
    public boolean isValid() {
        return id != null && !id.isEmpty()
            && type != null && !type.isEmpty()
            && baseUrl != null && !baseUrl.isEmpty()
            && apiKey != null && !apiKey.isEmpty();
    }
}
```

### 1.2 ProxyConfig.java

```java
package com.cherry.ai.core.config;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 代理配置
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProxyConfig {

    @JsonProperty("enabled")
    @Builder.Default
    private Boolean enabled = false;

    @JsonProperty("host")
    private String host;

    @JsonProperty("port")
    private Integer port;

    @JsonProperty("protocol")
    @Builder.Default
    private String protocol = "http";

    @JsonProperty("username")
    private String username;

    @JsonProperty("password")
    private String password;

    /**
     * 构建代理 URL
     */
    public String toUrl() {
        if (!enabled || host == null || port == null) {
            return null;
        }

        StringBuilder url = new StringBuilder(protocol).append("://");

        if (username != null && password != null) {
            url.append(username).append(":").append(password).append("@");
        }

        url.append(host).append(":").append(port);
        return url.toString();
    }
}
```

### 1.3 RateLimitConfig.java

```java
package com.cherry.ai.core.config;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 速率限制配置
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RateLimitConfig {

    /**
     * 每分钟最大请求数
     */
    @JsonProperty("requestsPerMinute")
    private Integer requestsPerMinute;

    /**
     * 每小时最大请求数
     */
    @JsonProperty("requestsPerHour")
    private Integer requestsPerHour;

    /**
     * 每天最大请求数
     */
    @JsonProperty("requestsPerDay")
    private Integer requestsPerDay;

    /**
     * 每分钟最大 token 数
     */
    @JsonProperty("tokensPerMinute")
    private Integer tokensPerMinute;
}
```

---

## 2. Provider 相关类

### 2.1 ProviderRegistry.java

```java
package com.cherry.ai.core.provider;

import com.cherry.ai.core.config.ProviderConfig;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Provider 注册表
 * 管理所有 AI Provider 的注册、查询和别名解析
 */
@Slf4j
@Component
public class ProviderRegistry {

    /**
     * Provider 配置存储 Map<providerId, ProviderConfig>
     */
    private final Map<String, ProviderConfig> providers = new ConcurrentHashMap<>();

    /**
     * 别名映射 Map<alias, providerId>
     */
    private final Map<String, String> aliases = new ConcurrentHashMap<>();

    /**
     * ChatClient 实例缓存 Map<providerId, ChatClient>
     */
    private final Map<String, ChatClient> chatClients = new ConcurrentHashMap<>();

    /**
     * Provider 工厂用于创建 ChatClient
     */
    private final ProviderFactory providerFactory;

    public ProviderRegistry(ProviderFactory providerFactory) {
        this.providerFactory = providerFactory;
    }

    /**
     * 注册 Provider
     */
    public void register(ProviderConfig config) {
        if (config == null || !config.isValid()) {
            log.warn("尝试注册无效的 Provider 配置: {}", config);
            return;
        }

        String id = config.getId();

        // 存储配置
        providers.put(id, config);

        // 注册别名
        if (config.getAliases() != null) {
            for (String alias : config.getAliases()) {
                aliases.put(alias, id);
                log.debug("注册别名: {} -> {}", alias, id);
            }
        }

        // 创建并缓存 ChatClient
        try {
            ChatClient client = providerFactory.createChatClient(config);
            chatClients.put(id, client);
            log.info("成功注册 Provider: {} (type: {})", id, config.getType());
        } catch (Exception e) {
            log.error("创建 ChatClient 失败: {}", id, e);
        }
    }

    /**
     * 批量注册 Providers
     */
    public void registerAll(List<ProviderConfig> configs) {
        if (configs == null) {
            return;
        }
        configs.forEach(this::register);
    }

    /**
     * 获取 Provider 配置
     */
    public Optional<ProviderConfig> get(String idOrAlias) {
        if (idOrAlias == null) {
            return Optional.empty();
        }

        // 直接查找
        ProviderConfig config = providers.get(idOrAlias);
        if (config != null) {
            return Optional.of(config);
        }

        // 通过别名查找
        String resolvedId = aliases.get(idOrAlias);
        if (resolvedId != null) {
            return Optional.ofNullable(providers.get(resolvedId));
        }

        return Optional.empty();
    }

    /**
     * 获取 ChatClient
     */
    public Optional<ChatClient> getChatClient(String idOrAlias) {
        String resolvedId = resolve(idOrAlias);
        if (resolvedId == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(chatClients.get(resolvedId));
    }

    /**
     * 解析别名到实际的 Provider ID
     */
    public String resolve(String aliasOrId) {
        if (aliasOrId == null) {
            return null;
        }

        // 如果直接存在,返回
        if (providers.containsKey(aliasOrId)) {
            return aliasOrId;
        }

        // 查找别名
        return aliases.get(aliasOrId);
    }

    /**
     * 注销 Provider
     */
    public void unregister(String id) {
        ProviderConfig config = providers.remove(id);
        if (config != null) {
            // 移除所有相关别名
            if (config.getAliases() != null) {
                config.getAliases().forEach(aliases::remove);
            }

            // 移除 ChatClient
            chatClients.remove(id);

            log.info("注销 Provider: {}", id);
        }
    }

    /**
     * 获取所有 Provider 配置
     */
    public List<ProviderConfig> getAll() {
        return new ArrayList<>(providers.values());
    }

    /**
     * 获取所有已启用的 Provider
     */
    public List<ProviderConfig> getAllEnabled() {
        return providers.values().stream()
                .filter(config -> Boolean.TRUE.equals(config.getEnabled()))
                .collect(Collectors.toList());
    }

    /**
     * 获取指定类型的所有 Provider
     */
    public List<ProviderConfig> getByType(String type) {
        return providers.values().stream()
                .filter(config -> type.equals(config.getType()))
                .collect(Collectors.toList());
    }

    /**
     * 检查 Provider 是否存在
     */
    public boolean has(String idOrAlias) {
        return resolve(idOrAlias) != null;
    }

    /**
     * 获取所有别名
     */
    public Map<String, String> getAllAliases() {
        return new HashMap<>(aliases);
    }

    /**
     * 清空所有注册的 Provider
     */
    public void clear() {
        providers.clear();
        aliases.clear();
        chatClients.clear();
        log.info("清空所有 Provider 注册");
    }

    /**
     * 获取注册的 Provider 数量
     */
    public int count() {
        return providers.size();
    }
}
```

### 2.2 ProviderFactory.java

```java
package com.cherry.ai.core.provider;

import com.cherry.ai.core.config.ProviderConfig;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.api.OpenAiApi;
import org.springframework.ai.anthropic.AnthropicChatModel;
import org.springframework.ai.anthropic.AnthropicChatOptions;
import org.springframework.ai.anthropic.api.AnthropicApi;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.HashMap;

/**
 * Provider 工厂
 * 负责根据配置创建对应的 ChatClient 实例
 */
@Slf4j
@Component
public class ProviderFactory {

    /**
     * Provider 类型到 Spring AI Provider ID 的静态映射
     * 保持与 Cherry Studio 的兼容性
     */
    private static final Map<String, String> STATIC_PROVIDER_MAPPING = Map.ofEntries(
        Map.entry("openai", "openai"),
        Map.entry("azure-openai", "azure"),
        Map.entry("anthropic", "anthropic"),
        Map.entry("gemini", "google"),
        Map.entry("google", "google"),
        Map.entry("bedrock", "bedrock"),
        Map.entry("vertex", "vertex"),
        Map.entry("cohere", "cohere"),
        Map.entry("mistral", "mistral"),
        Map.entry("ollama", "ollama"),
        Map.entry("huggingface", "huggingface"),
        Map.entry("grok", "xai"),
        Map.entry("xai", "xai"),
        Map.entry("openai-response", "openai"),
        Map.entry("deepseek", "openai"),
        Map.entry("zhipu", "openai"),
        Map.entry("moonshot", "openai")
    );

    /**
     * 创建 ChatClient
     */
    public ChatClient createChatClient(ProviderConfig config) {
        String springAiProvider = resolveProviderId(config);
        ChatModel chatModel = createChatModel(springAiProvider, config);

        return ChatClient.builder(chatModel)
                .defaultSystem(getDefaultSystemPrompt(config))
                .build();
    }

    /**
     * 解析 Provider ID
     * 将 Cherry Studio 的 provider type 映射到 Spring AI 的 provider
     */
    public String resolveProviderId(ProviderConfig config) {
        String type = config.getType();

        // 首先检查静态映射
        String mapped = STATIC_PROVIDER_MAPPING.get(type);
        if (mapped != null) {
            log.debug("Provider 类型映射: {} -> {}", type, mapped);
            return mapped;
        }

        // 如果没有映射,直接使用原类型
        log.debug("使用原始 Provider 类型: {}", type);
        return type;
    }

    /**
     * 创建 ChatModel
     */
    private ChatModel createChatModel(String provider, ProviderConfig config) {
        switch (provider.toLowerCase()) {
            case "openai":
                return createOpenAiChatModel(config);

            case "anthropic":
                return createAnthropicChatModel(config);

            case "google":
                return createGoogleChatModel(config);

            case "azure":
                return createAzureChatModel(config);

            case "ollama":
                return createOllamaChatModel(config);

            default:
                // 默认使用 OpenAI 兼容模式
                log.warn("未知的 Provider 类型: {}, 使用 OpenAI 兼容模式", provider);
                return createOpenAiChatModel(config);
        }
    }

    /**
     * 创建 OpenAI ChatModel
     */
    private ChatModel createOpenAiChatModel(ProviderConfig config) {
        OpenAiApi api = new OpenAiApi(
            config.getBaseUrl(),
            config.getApiKey()
        );

        OpenAiChatOptions options = OpenAiChatOptions.builder()
                .withModel(config.getModel())
                .withTemperature(0.7)
                .withMaxTokens(2000)
                .build();

        return new OpenAiChatModel(api, options);
    }

    /**
     * 创建 Anthropic ChatModel
     */
    private ChatModel createAnthropicChatModel(ProviderConfig config) {
        AnthropicApi api = new AnthropicApi(config.getApiKey());

        AnthropicChatOptions options = AnthropicChatOptions.builder()
                .withModel(config.getModel())
                .withTemperature(0.7)
                .withMaxTokens(2000)
                .build();

        return new AnthropicChatModel(api, options);
    }

    /**
     * 创建 Google (Gemini) ChatModel
     */
    private ChatModel createGoogleChatModel(ProviderConfig config) {
        // 使用 OpenAI 兼容模式 (Gemini 提供 OpenAI 兼容接口)
        return createOpenAiChatModel(config);
    }

    /**
     * 创建 Azure ChatModel
     */
    private ChatModel createAzureChatModel(ProviderConfig config) {
        // Azure OpenAI 使用特殊的 API 配置
        OpenAiApi api = new OpenAiApi(
            config.getBaseUrl(),
            config.getApiKey()
        );

        OpenAiChatOptions options = OpenAiChatOptions.builder()
                .withModel(config.getModel())
                .withTemperature(0.7)
                .withMaxTokens(2000)
                .build();

        return new OpenAiChatModel(api, options);
    }

    /**
     * 创建 Ollama ChatModel
     */
    private ChatModel createOllamaChatModel(ProviderConfig config) {
        // Ollama 使用 OpenAI 兼容模式
        return createOpenAiChatModel(config);
    }

    /**
     * 获取默认系统提示词
     */
    private String getDefaultSystemPrompt(ProviderConfig config) {
        Map<String, Object> extra =


config.getExtra();
        if (extra != null && extra.containsKey("systemPrompt")) {
            return (String) extra.get("systemPrompt");
        }
        return "You are a helpful AI assistant.";
    }
}
```

---

## 3. 消息和对话类

### 3.1 ChatMessage.java

```java
package com.cherry.ai.core.message;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * 聊天消息类
 * 对应 TypeScript 的 Message 接口
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChatMessage {

    /**
     * 消息 ID
     */
    @JsonProperty("id")
    private String id;

    /**
     * 消息角色: user, assistant, system, tool
     */
    @JsonProperty("role")
    private MessageRole role;

    /**
     * 消息内容
     */
    @JsonProperty("content")
    private String content;

    /**
     * 消息名称(可选,用于多用户对话)
     */
    @JsonProperty("name")
    private String name;

    /**
     * 工具调用列表
     */
    @JsonProperty("toolCalls")
    private List<ToolCall> toolCalls;

    /**
     * 工具调用 ID (当 role 为 tool 时使用)
     */
    @JsonProperty("toolCallId")
    private String toolCallId;

    /**
     * 附件列表(图片、文件等)
     */
    @JsonProperty("attachments")
    private List<MessageAttachment> attachments;

    /**
     * 创建时间
     */
    @JsonProperty("createdAt")
    @Builder.Default
    private Instant createdAt = Instant.now();

    /**
     * 更新时间
     */
    @JsonProperty("updatedAt")
    private Instant updatedAt;

    /**
     * Token 使用统计
     */
    @JsonProperty("usage")
    private TokenUsage usage;

    /**
     * 完成原因: stop, length, tool_calls, content_filter
     */
    @JsonProperty("finishReason")
    private String finishReason;

    /**
     * 元数据
     */
    @JsonProperty("metadata")
    private Map<String, Object> metadata;

    /**
     * 是否是用户消息
     */
    public boolean isUser() {
        return MessageRole.USER.equals(role);
    }

    /**
     * 是否是助手消息
     */
    public boolean isAssistant() {
        return MessageRole.ASSISTANT.equals(role);
    }

    /**
     * 是否是系统消息
     */
    public boolean isSystem() {
        return MessageRole.SYSTEM.equals(role);
    }

    /**
     * 是否是工具消息
     */
    public boolean isTool() {
        return MessageRole.TOOL.equals(role);
    }

    /**
     * 是否包含工具调用
     */
    public boolean hasToolCalls() {
        return toolCalls != null && !toolCalls.isEmpty();
    }
}
```

### 3.2 MessageRole.java

```java
package com.cherry.ai.core.message;

import com.fasterxml.jackson.annotation.JsonValue;

/**
 * 消息角色枚举
 */
public enum MessageRole {
    USER("user"),
    ASSISTANT("assistant"),
    SYSTEM("system"),
    TOOL("tool"),
    FUNCTION("function");

    private final String value;

    MessageRole(String value) {
        this.value = value;
    }

    @JsonValue
    public String getValue() {
        return value;
    }

    public static MessageRole fromString(String value) {
        for (MessageRole role : MessageRole.values()) {
            if (role.value.equalsIgnoreCase(value)) {
                return role;
            }
        }
        throw new IllegalArgumentException("Unknown role: " + value);
    }
}
```

### 3.3 MessageAttachment.java

```java
package com.cherry.ai.core.message;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 消息附件类
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MessageAttachment {

    /**
     * 附件类型: image, file, audio, video
     */
    @JsonProperty("type")
    private AttachmentType type;

    /**
     * 附件 URL 或 base64 数据
     */
    @JsonProperty("url")
    private String url;

    /**
     * 附件文件名
     */
    @JsonProperty("filename")
    private String filename;

    /**
     * MIME 类型
     */
    @JsonProperty("mimeType")
    private String mimeType;

    /**
     * 附件大小(字节)
     */
    @JsonProperty("size")
    private Long size;

    /**
     * 附件描述
     */
    @JsonProperty("description")
    private String description;
}
```

### 3.4 AttachmentType.java

```java
package com.cherry.ai.core.message;

import com.fasterxml.jackson.annotation.JsonValue;

/**
 * 附件类型枚举
 */
public enum AttachmentType {
    IMAGE("image"),
    FILE("file"),
    AUDIO("audio"),
    VIDEO("video");

    private final String value;

    AttachmentType(String value) {
        this.value = value;
    }

    @JsonValue
    public String getValue() {
        return value;
    }
}
```

### 3.5 TokenUsage.java

```java
package com.cherry.ai.core.message;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Token 使用统计
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TokenUsage {

    /**
     * 提示词 token 数
     */
    @JsonProperty("promptTokens")
    private Integer promptTokens;

    /**
     * 完成 token 数
     */
    @JsonProperty("completionTokens")
    private Integer completionTokens;

    /**
     * 总 token 数
     */
    @JsonProperty("totalTokens")
    private Integer totalTokens;

    /**
     * 计算总 token 数
     */
    public int calculateTotal() {
        int prompt = promptTokens != null ? promptTokens : 0;
        int completion = completionTokens != null ? completionTokens : 0;
        return prompt + completion;
    }
}
```

### 3.6 Conversation.java

```java
package com.cherry.ai.core.conversation;

import com.cherry.ai.core.message.ChatMessage;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 对话类
 * 管理一个完整的对话会话
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Conversation {

    /**
     * 对话 ID
     */
    @JsonProperty("id")
    private String id;

    /**
     * 对话标题
     */
    @JsonProperty("title")
    private String title;

    /**
     * 使用的 Provider ID
     */
    @JsonProperty("providerId")
    private String providerId;

    /**
     * 使用的模型
     */
    @JsonProperty("model")
    private String model;

    /**
     * 系统提示词
     */
    @JsonProperty("systemPrompt")
    private String systemPrompt;

    /**
     * 消息列表
     */
    @JsonProperty("messages")
    @Builder.Default
    private List<ChatMessage> messages = new ArrayList<>();

    /**
     * 创建时间
     */
    @JsonProperty("createdAt")
    @Builder.Default
    private Instant createdAt = Instant.now();

    /**
     * 更新时间
     */
    @JsonProperty("updatedAt")
    private Instant updatedAt;

    /**
     * 对话元数据
     */
    @JsonProperty("metadata")
    private Map<String, Object> metadata;

    /**
     * 是否已归档
     */
    @JsonProperty("archived")
    @Builder.Default
    private Boolean archived = false;

    /**
     * 是否置顶
     */
    @JsonProperty("pinned")
    @Builder.Default
    private Boolean pinned = false;

    /**
     * 添加消息
     */
    public void addMessage(ChatMessage message) {
        if (messages == null) {
            messages = new ArrayList<>();
        }
        messages.add(message);
        this.updatedAt = Instant.now();
    }

    /**
     * 获取最后一条消息
     */
    public ChatMessage getLastMessage() {
        if (messages == null || messages.isEmpty()) {
            return null;
        }
        return messages.get(messages.size() - 1);
    }

    /**
     * 获取消息数量
     */
    public int getMessageCount() {
        return messages != null ? messages.size() : 0;
    }

    /**
     * 清空消息
     */
    public void clearMessages() {
        if (messages != null) {
            messages.clear();
        }
        this.updatedAt = Instant.now();
    }
}
```

---

## 4. 工具调用类

### 4.1 ToolCall.java

```java
package com.cherry.ai.core.tool;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 工具调用类
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ToolCall {

    /**
     * 工具调用 ID
     */
    @JsonProperty("id")
    private String id;

    /**
     * 工具类型,通常是 "function"
     */
    @JsonProperty("type")
    @Builder.Default
    private String type = "function";

    /**
     * 函数调用信息
     */
    @JsonProperty("function")
    private FunctionCall function;
}
```

### 4.2 FunctionCall.java

```java
package com.cherry.ai.core.tool;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * 函数调用类
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FunctionCall {

    /**
     * 函数名称
     */
    @JsonProperty("name")
    private String name;

    /**
     * 函数参数(JSON 字符串)
     */
    @JsonProperty("arguments")
    private String arguments;

    /**
     * 解析参数为 Map
     */
    public Map<String, Object> parseArguments() throws JsonProcessingException {
        ObjectMapper mapper = new ObjectMapper();
        return mapper.readValue(arguments, Map.class);
    }

    /**
     * 从 Map 设置参数
     */
    public void setArgumentsFromMap(Map<String, Object> args) throws JsonProcessingException {
        ObjectMapper mapper = new ObjectMapper();
        this.arguments = mapper.writeValueAsString(args);
    }
}
```

### 4.3 ToolDefinition.java

```java
package com.cherry.ai.core.tool;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * 工具定义类
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ToolDefinition {

    /**
     * 工具类型
     */
    @JsonProperty("type")
    @Builder.Default
    private String type = "function";

    /**
     * 函数定义
     */
    @JsonProperty("function")
    private FunctionDefinition function;
}
```

### 4.4 FunctionDefinition.java

```java
package com.cherry.ai.core.tool;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * 函数定义类
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FunctionDefinition {

    /**
     * 函数名称
     */
    @JsonProperty("name")
    private String name;

    /**
     * 函数描述
     */
    @JsonProperty("description")
    private String description;

    /**
     * 参数 schema (JSON Schema 格式)
     */
    @JsonProperty("parameters")
    private Map<String, Object> parameters;

    /**
     * 是否严格模式
     */
    @JsonProperty("strict")
    @Builder.Default
    private Boolean strict = false;
}
```

### 4.5 ToolExecutor.java

```java
package com.cherry.ai.core.tool;

import com.fasterxml.jackson.core.JsonProcessingException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * 工具执行器
 * 管理和执行工具函数
 */
@Slf4j
@Component
public class ToolExecutor {

    /**
     * 注册的工具函数 Map<functionName, executor>
     */
    private final Map<String, Function<Map<String, Object>, Object>> tools = new ConcurrentHashMap<>();

    /**
     * 注册的工具定义
     */
    private final Map<String, ToolDefinition> definitions = new ConcurrentHashMap<>();

    /**
     * 注册工具
     */
    public void registerTool(ToolDefinition definition, Function<Map<String, Object>, Object> executor) {
        String name = definition.getFunction().getName();
        definitions.put(name, definition);
        tools.put(name, executor);
        log.info("注册工具: {}", name);
    }

    /**
     * 执行工具
     */
    public Object executeTool(ToolCall toolCall) {
        try {
            FunctionCall functionCall = toolCall.getFunction();
            String functionName = functionCall.getName();

            Function<Map<String, Object>, Object> executor = tools.get(functionName);
            if (executor == null) {
                log.error("未找到工具: {}", functionName);
                return Map.of("error", "Tool not found: " + functionName);
            }

            Map<String, Object> args = functionCall.parseArguments();
            log.debug("执行工具: {} with args: {}", functionName, args);

            return executor.apply(args);
        } catch (JsonProcessingException e) {
            log.error("解析工具参数失败", e);
            return Map.of("error", "Failed to parse arguments: " + e.getMessage());
        } catch (Exception e) {
            log.error("执行工具失败", e);
            return Map.of("error", "Tool execution failed: " + e.getMessage());
        }
    }

    /**
     * 获取所有工具定义
     */
    public java.util.List<ToolDefinition> getAllDefinitions() {
        return new java.util.ArrayList<>(definitions.values());
    }

    /**
     * 检查工具是否存在
     */
    public boolean hasTool(String name) {
        return tools.containsKey(name);
    }

    /**
     * 注销工具
     */
    public void unregisterTool(String name) {
        tools.remove(name);
        definitions.remove(name);
        log.info("注销工具: {}", name);
    }
}
```

---

## 5. 中间件系统

### 5.1 Middleware.java

```java
package com.cherry.ai.core.middleware;

import reactor.core.publisher.Mono;

/**
 * 中间件接口
 * 用于处理请求和响应的拦截和修改
 */
@FunctionalInterface
public interface Middleware<T> {

    /**
     * 执行中间件逻辑
     *
     * @param context 上下文对象
     * @param next 下一个中间件
     * @return 处理后的结果
     */
    Mono<T> execute(MiddlewareContext context, MiddlewareChain<T> next);
}
```

### 5.2 MiddlewareContext.java

```java
package com.cherry.ai.core.middleware;

import com.cherry.ai.core.config.ProviderConfig;
import com.cherry.ai.core.message.ChatMessage;
import lombok.Builder;
import lombok.Data;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 中间件上下文
 * 携带请求过程中的所有数据
 */
@Data
@Builder
public class MiddlewareContext {

    /**
     * Provider 配置
     */
    private ProviderConfig providerConfig;

    /**
     * 消息列表
     */
    private List<ChatMessage> messages;

    /**
     * 系统提示词
     */
    private String systemPrompt;

    /**
     * 模型名称
     */
    private String model;

    /**
     * 温度参数
     */
    private Double temperature;

    /**
     * 最大 token 数
     */
    private Integer maxTokens;

    /**
     * 是否流式响应
     */
    @Builder.Default
    private Boolean stream = false;

    /**
     * 工具列表
     */
    private List<com.cherry.ai.core.tool.ToolDefinition> tools;

    /**
     * 额外参数
     */
    @Builder.Default
    private Map<String, Object> extra = new HashMap<>();

    /**
     * 添加额外参数
     */
    public void putExtra(String key, Object value) {
        if (extra == null) {
            extra = new HashMap<>();
        }
        extra.put(key, value);
    }

    /**
     * 获取额外参数
     */
    @SuppressWarnings("unchecked")
    public <T> T getExtra(String key) {
        return extra != null ? (T) extra.get(key) : null;
    }
}
```

### 5.3 MiddlewareChain.java

```java
package com.cherry.ai.core.middleware;

import reactor.core.publisher.Mono;

/**
 * 中间件链
 */
@FunctionalInterface
public interface MiddlewareChain<T> {

    /**
     * 执行下一个中间件
     *
     * @param context 上下文
     * @return 处理结果
     */
    Mono<T> proceed(MiddlewareContext context);
}
```

### 5.4 MiddlewareManager.java

```java
package com.cherry.ai.core.middleware;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * 中间件管理器
 * 管理中间件的注册和执行
 */
@Slf4j
@Component
public class MiddlewareManager<T> {

    /**
     * 中间件列表
     */
    private final List<Middleware<T>> middlewares = new ArrayList<>();

    /**
     * 添加中间件
     */
    public void use(Middleware<T> middleware) {
        middlewares.add(middleware);
        log.debug("添加中间件: {}",


middleware.getClass().getSimpleName());
    }

    /**
     * 执行中间件链
     */
    public Mono<T> execute(MiddlewareContext context, Function<MiddlewareContext, Mono<T>> finalHandler) {
        return buildChain(0, context, finalHandler);
    }

    /**
     * 递归构建中间件链
     */
    private Mono<T> buildChain(int index, MiddlewareContext context, Function<MiddlewareContext, Mono<T>> finalHandler) {
        if (index >= middlewares.size()) {
            // 到达链尾,执行最终处理器
            return finalHandler.apply(context);
        }

        Middleware<T> current = middlewares.get(index);
        MiddlewareChain<T> next = ctx -> buildChain(index + 1, ctx, finalHandler);

        return current.execute(context, next);
    }

    /**
     * 清空所有中间件
     */
    public void clear() {
        middlewares.clear();
        log.info("清空所有中间件");
    }

    /**
     * 获取中间件数量
     */
    public int size() {
        return middlewares.size();
    }
}
```

### 5.5 内置中间件示例

```java
package com.cherry.ai.core.middleware.builtin;

import com.cherry.ai.core.middleware.Middleware;
import com.cherry.ai.core.middleware.MiddlewareChain;
import com.cherry.ai.core.middleware.MiddlewareContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * 日志中间件
 */
@Slf4j
@Component
public class LoggingMiddleware<T> implements Middleware<T> {

    @Override
    public Mono<T> execute(MiddlewareContext context, MiddlewareChain<T> next) {
        long startTime = System.currentTimeMillis();

        log.info("请求开始 - Provider: {}, Model: {}",
            context.getProviderConfig().getId(),
            context.getModel());

        return next.proceed(context)
            .doOnSuccess(result -> {
                long duration = System.currentTimeMillis() - startTime;
                log.info("请求完成 - 耗时: {}ms", duration);
            })
            .doOnError(error -> {
                long duration = System.currentTimeMillis() - startTime;
                log.error("请求失败 - 耗时: {}ms, 错误: {}", duration, error.getMessage());
            });
    }
}

/**
 * 重试中间件
 */
@Slf4j
@Component
public class RetryMiddleware<T> implements Middleware<T> {

    private static final int MAX_RETRIES = 3;
    private static final long RETRY_DELAY_MS = 1000;

    @Override
    public Mono<T> execute(MiddlewareContext context, MiddlewareChain<T> next) {
        return next.proceed(context)
            .retry(MAX_RETRIES)
            .doOnError(error -> log.warn("重试失败: {}", error.getMessage()));
    }
}

/**
 * 速率限制中间件
 */
@Slf4j
@Component
public class RateLimitMiddleware<T> implements Middleware<T> {

    @Override
    public Mono<T> execute(MiddlewareContext context, MiddlewareChain<T> next) {
        // 实现速率限制逻辑
        // 这里简化实现,实际应使用令牌桶或滑动窗口算法
        return next.proceed(context);
    }
}
```

---

## 6. 客户端实现

### 6.1 FlexibleAIClient.java

```java
package com.cherry.ai.core.client;

import com.cherry.ai.core.config.ProviderConfig;
import com.cherry.ai.core.conversation.Conversation;
import com.cherry.ai.core.message.ChatMessage;
import com.cherry.ai.core.message.MessageRole;
import com.cherry.ai.core.middleware.MiddlewareContext;
import com.cherry.ai.core.middleware.MiddlewareManager;
import com.cherry.ai.core.provider.ProviderRegistry;
import com.cherry.ai.core.tool.ToolDefinition;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 灵活的 AI 客户端
 * 统一的 AI 交互接口
 */
@Slf4j
@Component
public class FlexibleAIClient {

    private final ProviderRegistry providerRegistry;
    private final MiddlewareManager<ChatResponse> middlewareManager;

    public FlexibleAIClient(ProviderRegistry providerRegistry,
                           MiddlewareManager<ChatResponse> middlewareManager) {
        this.providerRegistry = providerRegistry;
        this.middlewareManager = middlewareManager;
    }

    /**
     * 发送聊天请求
     */
    public Mono<ChatMessage> chat(ChatRequest request) {
        return Mono.defer(() -> {
            // 获取 Provider 配置
            ProviderConfig config = providerRegistry.get(request.getProviderId())
                .orElseThrow(() -> new IllegalArgumentException("Provider not found: " + request.getProviderId()));

            // 获取 ChatClient
            ChatClient chatClient = providerRegistry.getChatClient(request.getProviderId())
                .orElseThrow(() -> new IllegalStateException("ChatClient not available"));

            // 构建中间件上下文
            MiddlewareContext context = MiddlewareContext.builder()
                .providerConfig(config)
                .messages(request.getMessages())
                .systemPrompt(request.getSystemPrompt())
                .model(request.getModel())
                .temperature(request.getTemperature())
                .maxTokens(request.getMaxTokens())
                .stream(false)
                .tools(request.getTools())
                .build();

            // 执行中间件链
            return middlewareManager.execute(context, ctx -> {
                // 转换消息格式
                List<Message> springAiMessages = convertMessages(ctx.getMessages());

                // 添加系统提示词
                if (ctx.getSystemPrompt() != null) {
                    springAiMessages.add(0, new SystemMessage(ctx.getSystemPrompt()));
                }

                // 创建 Prompt
                Prompt prompt = new Prompt(springAiMessages);

                // 调用 ChatClient
                return Mono.fromCallable(() -> chatClient.prompt(prompt).call().chatResponse());
            }).map(this::convertResponse);
        });
    }

    /**
     * 流式聊天请求
     */
    public Flux<String> chatStream(ChatRequest request) {
        return Flux.defer(() -> {
            // 获取 Provider 配置和 ChatClient
            ProviderConfig config = providerRegistry.get(request.getProviderId())
                .orElseThrow(() -> new IllegalArgumentException("Provider not found: " + request.getProviderId()));

            ChatClient chatClient = providerRegistry.getChatClient(request.getProviderId())
                .orElseThrow(() -> new IllegalStateException("ChatClient not available"));

            // 转换消息格式
            List<Message> springAiMessages = convertMessages(request.getMessages());

            if (request.getSystemPrompt() != null) {
                springAiMessages.add(0, new SystemMessage(request.getSystemPrompt()));
            }

            Prompt prompt = new Prompt(springAiMessages);

            // 执行流式调用
            return chatClient.prompt(prompt).stream().content();
        });
    }

    /**
     * 转换消息格式: ChatMessage -> Spring AI Message
     */
    private List<Message> convertMessages(List<ChatMessage> messages) {
        return messages.stream()
            .map(msg -> {
                switch (msg.getRole()) {
                    case USER:
                        return new UserMessage(msg.getContent());
                    case ASSISTANT:
                        return new AssistantMessage(msg.getContent());
                    case SYSTEM:
                        return new SystemMessage(msg.getContent());
                    default:
                        return new UserMessage(msg.getContent());
                }
            })
            .collect(Collectors.toList());
    }

    /**
     * 转换响应格式: ChatResponse -> ChatMessage
     */
    private ChatMessage convertResponse(ChatResponse response) {
        return ChatMessage.builder()
            .id(UUID.randomUUID().toString())
            .role(MessageRole.ASSISTANT)
            .content(response.getResult().getOutput().getContent())
            .createdAt(java.time.Instant.now())
            .build();
    }

    /**
     * 使用对话上下文发送消息
     */
    public Mono<ChatMessage> chatWithConversation(Conversation conversation, String userMessage) {
        // 添加用户消息到对话
        ChatMessage userMsg = ChatMessage.builder()
            .id(UUID.randomUUID().toString())
            .role(MessageRole.USER)
            .content(userMessage)
            .createdAt(java.time.Instant.now())
            .build();

        conversation.addMessage(userMsg);

        // 创建请求
        ChatRequest request = ChatRequest.builder()
            .providerId(conversation.getProviderId())
            .model(conversation.getModel())
            .systemPrompt(conversation.getSystemPrompt())
            .messages(conversation.getMessages())
            .build();

        // 发送请求
        return chat(request)
            .doOnSuccess(response -> {
                // 添加响应到对话
                conversation.addMessage(response);
            });
    }
}
```

### 6.2 ChatRequest.java

```java
package com.cherry.ai.core.client;

import com.cherry.ai.core.message.ChatMessage;
import com.cherry.ai.core.tool.ToolDefinition;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

/**
 * 聊天请求类
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChatRequest {

    /**
     * Provider ID
     */
    private String providerId;

    /**
     * 模型名称
     */
    private String model;

    /**
     * 系统提示词
     */
    private String systemPrompt;

    /**
     * 消息列表
     */
    private List<ChatMessage> messages;

    /**
     * 温度参数 (0.0-2.0)
     */
    @Builder.Default
    private Double temperature = 0.7;

    /**
     * 最大 token 数
     */
    @Builder.Default
    private Integer maxTokens = 2000;

    /**
     * Top P
     */
    private Double topP;

    /**
     * 频率惩罚
     */
    private Double frequencyPenalty;

    /**
     * 存在惩罚
     */
    private Double presencePenalty;

    /**
     * 停止词列表
     */
    private List<String> stop;

    /**
     * 工具列表
     */
    private List<ToolDefinition> tools;

    /**
     * 工具选择策略
     */
    private String toolChoice;

    /**
     * 额外参数
     */
    private Map<String, Object> extra;
}
```

---

## 7. MCP 集成

### 7.1 McpServer.java

```java
package com.cherry.ai.mcp;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

/**
 * MCP 服务器配置
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class McpServer {

    /**
     * 服务器 ID
     */
    @JsonProperty("id")
    private String id;

    /**
     * 服务器名称
     */
    @JsonProperty("name")
    private String name;

    /**
     * 服务器类型: stdio, sse
     */
    @JsonProperty("type")
    private String type;

    /**
     * 命令 (for stdio)
     */
    @JsonProperty("command")
    private String command;

    /**
     * 参数列表
     */
    @JsonProperty("args")
    private List<String> args;

    /**
     * 环境变量
     */
    @JsonProperty("env")
    private Map<String, String> env;

    /**
     * SSE URL (for sse)
     */
    @JsonProperty("url")
    private String url;

    /**
     * 是否启用
     */
    @JsonProperty("enabled")
    @Builder.Default
    private Boolean enabled = true;

    /**
     * 自动启动
     */
    @JsonProperty("autoStart")
    @Builder.Default
    private Boolean
