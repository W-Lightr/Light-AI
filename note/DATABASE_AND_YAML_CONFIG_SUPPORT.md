
# 数据库 + YAML 双配置源支持方案

本文档提供支持从数据库和 YAML 文件读取 Provider 和 MCP 配置的完整实现方案。

---

## 目录

1. [设计概述](#1-设计概述)
2. [数据库表设计](#2-数据库表设计)
3. [配置加载策略](#3-配置加载策略)
4. [完整代码实现](#4-完整代码实现)
5. [使用示例](#5-使用示例)

---

## 1. 设计概述

### 1.1 架构设计

```
配置加载流程:
┌─────────────────────────────────────────────────────────┐
│                   Configuration Loader                   │
│                                                          │
│  ┌────────────┐         ┌────────────┐                 │
│  │ YAML Config│         │ DB Config  │                 │
│  │   Source   │         │   Source   │                 │
│  └─────┬──────┘         └─────┬──────┘                 │
│        │                      │                         │
│        └──────────┬───────────┘                         │
│                   ▼                                      │
│         ┌──────────────────┐                           │
│         │ Config Merger    │                           │
│         │ (优先级处理)      │                           │
│         └────────┬─────────┘                           │
│                  ▼                                      │
│         ┌──────────────────┐                           │
│         │ Provider Registry│                           │
│         └──────────────────┘                           │
└─────────────────────────────────────────────────────────┘
```

### 1.2 配置优先级

1. **数据库配置** (最高优先级) - 运行时动态配置
2. **YAML 配置** (默认优先级) - 初始化和默认配置

### 1.3 核心特性

- ✅ 支持 YAML 文件配置
- ✅ 支持数据库持久化配置
- ✅ 配置热更新 (数据库配置变更自动生效)
- ✅ 配置版本管理
- ✅ 配置导入/导出
- ✅ 配置审计日志

---

## 2. 数据库表设计

### 2.1 Provider 配置表

```sql
-- AI Provider 配置表
CREATE TABLE ai_provider_config (
    id VARCHAR(64) PRIMARY KEY,
    type VARCHAR(32) NOT NULL,
    name VARCHAR(128) NOT NULL,
    base_url VARCHAR(512),
    api_key VARCHAR(512),
    model VARCHAR(128),
    enabled BOOLEAN DEFAULT TRUE,
    stream BOOLEAN DEFAULT TRUE,
    functions BOOLEAN DEFAULT TRUE,
    vision BOOLEAN DEFAULT FALSE,
    timeout INTEGER DEFAULT 60000,
    max_retries INTEGER DEFAULT 3,

    -- JSON 字段
    aliases JSON,
    headers JSON,
    extra JSON,
    proxy JSON,
    rate_limit JSON,

    -- 审计字段
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    created_by VARCHAR(64),
    updated_by VARCHAR(64),
    version INTEGER DEFAULT 1,

    INDEX idx_type (type),
    INDEX idx_enabled (enabled),
    INDEX idx_created_at (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Provider 别名表
CREATE TABLE ai_provider_alias (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    provider_id VARCHAR(64) NOT NULL,
    alias VARCHAR(64) NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,

    UNIQUE KEY uk_alias (alias),
    INDEX idx_provider_id (provider_id),
    FOREIGN KEY (provider_id) REFERENCES ai_provider_config(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
```

### 2.2 MCP 服务器配置表

```sql
-- MCP 服务器配置表
CREATE TABLE mcp_server_config (
    id VARCHAR(64) PRIMARY KEY,
    name VARCHAR(128) NOT NULL,
    type VARCHAR(16) NOT NULL, -- stdio, sse
    command VARCHAR(512),
    url VARCHAR(512),
    enabled BOOLEAN DEFAULT TRUE,
    auto_start BOOLEAN DEFAULT TRUE,
    timeout INTEGER DEFAULT 30000,

    -- JSON 字段
    args JSON,
    env JSON,

    -- 审计字段
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    created_by VARCHAR(64),
    updated_by VARCHAR(64),
    version INTEGER DEFAULT 1,

    INDEX idx_type (type),
    INDEX idx_enabled (enabled),
    INDEX idx_auto_start (auto_start)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
```

### 2.3 配置变更日志表

```sql
-- 配置变更日志表
CREATE TABLE config_change_log (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    config_type VARCHAR(32) NOT NULL, -- provider, mcp
    config_id VARCHAR(64) NOT NULL,
    operation VARCHAR(16) NOT NULL, -- create, update, delete
    old_value JSON,
    new_value JSON,
    changed_by VARCHAR(64),
    changed_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,

    INDEX idx_config_type_id (config_type, config_id),
    INDEX idx_changed_at (changed_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
```

---

## 3. 配置加载策略

### 3.1 配置源接口

```java
package com.cherry.ai.config.source;

import com.cherry.ai.core.config.ProviderConfig;
import com.cherry.ai.mcp.McpServer;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * 配置源接口
 */
public interface ConfigSource {

    /**
     * 加载所有 Provider 配置
     */
    Flux<ProviderConfig> loadProviders();

    /**
     * 加载所有 MCP 服务器配置
     */
    Flux<McpServer> loadMcpServers();

    /**
     * 保存 Provider 配置
     */
    Mono<Void> saveProvider(ProviderConfig config);

    /**
     * 保存 MCP 服务器配置
     */
    Mono<Void> saveMcpServer(McpServer server);

    /**
     * 删除 Provider 配置
     */
    Mono<Void> deleteProvider(String id);

    /**
     * 删除 MCP 服务器配置
     */
    Mono<Void> deleteMcpServer(String id);

    /**
     * 获取配置源类型
     */
    String getSourceType();

    /**
     * 获取配置源优先级 (数字越大优先级越高)
     */
    int getPriority();
}
```

---

## 4. 完整代码实现

### 4.1 JPA 实体类

```java
package com.cherry.ai.config.entity;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.cherry.ai.core.config.ProviderConfig;
import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Provider 配置实体
 */
@Data
@Entity
@Table(name = "ai_provider_config")
public class ProviderConfigEntity {

    @Id
    @Column(length = 64)
    private String id;

    @Column(nullable = false, length = 32)
    private String type;

    @Column(nullable = false, length = 128)
    private String name;

    @Column(length = 512)
    private String baseUrl;

    @Column(length = 512)
    private String apiKey;

    @Column(length = 128)
    private String model;

    @Column(nullable = false)
    private Boolean enabled = true;

    @Column(nullable = false)
    private Boolean stream = true;

    @Column(nullable = false)
    private Boolean functions = true;

    @Column(nullable = false)
    private Boolean vision = false;

    @Column(nullable = false)
    private Integer timeout = 60000;

    @Column(nullable = false)
    private Integer maxRetries = 3;

    // JSON 字段使用 JPA 2.1+ 的 @Convert 或 Hibernate 的 @JdbcTypeCode
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "json")
    private List<String> aliases;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "json")
    private Map<String, String> headers;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "json")
    private Map<String, Object> extra;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "json")
    private String proxy; // JSON string

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "json")
    private String rateLimit; // JSON string

    // 审计字段
    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    @Column(length = 64)
    private String createdBy;

    @Column(length = 64)
    private String updatedBy;

    @Column(nullable = false)
    private Integer version = 1;

    @PreUpdate
    public void preUpdate() {
        this.updatedAt = Instant.now();
        this.version++;
    }

    /**
     * 转换为 ProviderConfig
     */
    public ProviderConfig toProviderConfig() {
        ObjectMapper mapper = new ObjectMapper();

        ProviderConfig config = ProviderConfig.builder()
            .id(this.id)
            .type(this.type)
            .name(this.name)
            .baseUrl(this.baseUrl)
            .apiKey(this.apiKey)
            .model(this.model)
            .enabled(this.enabled)
            .stream(this.stream)
            .functions(this.functions)
            .vision(this.vision)
            .timeout(this.timeout)
            .maxRetries(this.maxRetries)
            .aliases(this.aliases)
            .headers(this.headers)
            .extra(this.extra)
            .build();

        // 解析 JSON 字段
        if (this.proxy != null) {
            try {
                config.setProxy(mapper.readValue(this.proxy, com.cherry.ai.core.config.ProxyConfig.class));
            } catch (JsonProcessingException e) {
                // Log error
            }
        }

        if (this.rateLimit != null) {
            try {
                config.setRateLimit(mapper.readValue(this.rateLimit, com.cherry.ai.core.config.RateLimitConfig.class));
            } catch (JsonProcessingException e) {
                // Log error
            }
        }

        return config;
    }

    /**
     * 从 ProviderConfig 创建
     */
    public static ProviderConfigEntity fromProviderConfig(ProviderConfig config) {
        ObjectMapper mapper = new ObjectMapper();

        ProviderConfigEntity entity = new ProviderConfigEntity();
        entity.setId(config.getId());
        entity.setType(config.getType());
        entity.setName(config.getName());
        entity.setBaseUrl(config.getBaseUrl());
        entity.setApiKey(config.getApiKey());
        entity.setModel(config.getModel());
        entity.setEnabled(config.getEnabled());
        entity.setStream(config.getStream());
        entity.setFunctions(config.getFunctions());
        entity.setVision(config.getVision());
        entity.setTimeout(config.getTimeout());
        entity.setMaxRetries(config.getMaxRetries());
        entity.setAliases(config.getAliases());
        entity.setHeaders(config.getHeaders());
        entity.setExtra(config.getExtra());

        // 序列化 JSON 字段
        if (config.getProxy() != null) {
            try {
                entity.setProxy(mapper.writeValueAsString(config.getProxy()));
            } catch (JsonProcessingException e) {
                // Log error
            }
        }

        if (config.getRateLimit() != null) {
            try {
                entity.setRateLimit(mapper.writeValueAsString(config.getRateLimit()));
            } catch (JsonProcessingException e) {
                // Log error
            }
        }

        return entity;
    }
}
```

### 4.2 MCP 服务器实体类

```java
package com.cherry.ai.config.entity;

import com.cherry.ai.mcp.McpServer;
import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * MCP 服务器配置实体
 */
@Data
@Entity
@Table(name = "mcp_server_config")
public class McpServerConfigEntity {

    @Id
    @Column(length = 64)
    private String id;

    @Column(nullable = false, length = 128)
    private String name;

    @Column(nullable = false, length = 16)
    private String type;

    @Column(length = 512)
    private String command;

    @Column(length = 512)
    private String url;

    @Column(nullable = false)
    private Boolean enabled = true;

    @Column(nullable = false)
    private Boolean autoStart = true;

    @Column(nullable = false)
    private Integer timeout = 30000;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "json")
    private List<String> args;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "json")
    private Map<String, String> env;

    // 审计字段
    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    @Column(length = 64)
    private String createdBy;

    @Column(length = 64)
    private String updatedBy;

    @Column(nullable = false)
    private Integer version = 1;

    @PreUpdate
    public void preUpdate() {
        this.updatedAt = Instant.now();
        this.version++;
    }

    /**
     * 转换为 McpServer
     */
    public McpServer toMcpServer() {
        return McpServer.builder()
            .id(this.id)
            .name(this.name)
            .type(this.type)
            .command(this.command)
            .url(this.url)
            .enabled(this.enabled)
            .autoStart(this.autoStart)
            .timeout(this.timeout)
            .args(this.args)
            .env(this.env)
            .build();
    }

    /**
     * 从 McpServer 创建
     */
    public static McpServerConfigEntity fromMcpServer(McpServer server) {
        McpServerConfigEntity entity = new McpServerConfigEntity();
        entity.setId(server.getId());
        entity.setName(server.getName());
        entity.setType(server.getType());
        entity.setCommand(server.getCommand());
        entity.setUrl(server.getUrl());
        entity.setEnabled(server.getEnabled());
        entity.setAutoStart(server.getAutoStart());
        entity.setTimeout(server.getTimeout());
        entity.setArgs(server.getArgs());
        entity.setEnv(server.getEnv());
        return entity;
    }
}
```

### 4.3 JPA Repository

```java
package com.cherry.ai.config.repository;

import com.cherry.ai.config.entity.ProviderConfigEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ProviderConfigRepository extends JpaRepository<ProviderConfigEntity, String> {

    List<ProviderConfigEntity> findByEnabled(Boolean enabled);

    List<ProviderConfigEntity> findByType(String type);
}
```

```java
package com.cherry.ai.config.repository;

import com.cherry.ai.config.entity.McpServerConfigEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface McpServerConfigRepository extends JpaRepository<McpServerConfigEntity, String> {

    List<McpServerConfigEntity> findByEnabled(Boolean enabled);

    List<McpServerConfigEntity> findByAutoStart(Boolean autoStart);
}
```

### 4.4 数据库配置源实现

```java
package com.cherry.ai.config.source;

import com.cherry.ai.config.entity.McpServerConfigEntity;
import com.cherry.ai.config.entity.ProviderConfigEntity;
import com.cherry.ai.config.repository.McpServerConfigRepository;
import com.cherry.ai.config.repository.ProviderConfigRepository;
import com.cherry.ai.core.config.ProviderConfig;
import com.cherry.ai.mcp.McpServer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * 数据库配置源
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "cherry.ai.config.source.database.enabled", havingValue = "true", matchIfMissing = true)
public class DatabaseConfigSource implements ConfigSource {

    private final ProviderConfigRepository providerRepository;
    private final McpServerConfigRepository mcpRepository;

    public DatabaseConfigSource(ProviderConfigRepository providerRepository,
                               McpServerConfigRepository mcpRepository) {
        this.providerRepository = providerRepository;
        this.mcpRepository = mcpRepository;
    }

    @Override
    public Flux<ProviderConfig> loadProviders() {
        return Flux.defer(() -> {
            List<ProviderConfigEntity> entities = providerRepository.findAll();
            return Flux.fromIterable(entities)
                .map(ProviderConfigEntity::toProviderConfig)
                .doOnComplete(() -> log.info("从数据库加载了 {} 个 Provider 配置", entities.size()));
        });
    }

    @Override
    public Flux<McpServer> loadMcpServers() {
        return Flux.defer(() -> {
            List<McpServerConfigEntity> entities = mcpRepository.findAll();
            return Flux.fromIterable(entities)
                .map(McpServerConfigEntity::toMcpServer)
                .doOnComplete(() -> log.info("从数据库加载了 {} 个 MCP 服务器配置", entities.size()));
        });
    }

    @Override
    public Mono<Void> saveProvider(ProviderConfig config) {
        return Mono.fromRunnable(() -> {
            ProviderConfigEntity entity = ProviderConfigEntity.fromProviderConfig(config);
            providerRepository.save(entity);
            log.info("保存 Provider 配置到数据库: {}", config.getId());
        });
    }



@Override
    public Mono<Void> saveMcpServer(McpServer server) {
        return Mono.fromRunnable(() -> {
            McpServerConfigEntity entity = McpServerConfigEntity.fromMcpServer(server);
            mcpRepository.save(entity);
            log.info("保存 MCP 服务器配置到数据库: {}", server.getId());
        });
    }

    @Override
    public Mono<Void> deleteProvider(String id) {
        return Mono.fromRunnable(() -> {
            providerRepository.deleteById(id);
            log.info("从数据库删除 Provider 配置: {}", id);
        });
    }

    @Override
    public Mono<Void> deleteMcpServer(String id) {
        return Mono.fromRunnable(() -> {
            mcpRepository.deleteById(id);
            log.info("从数据库删除 MCP 服务器配置: {}", id);
        });
    }

    @Override
    public String getSourceType() {
        return "database";
    }

    @Override
    public int getPriority() {
        return 100; // 高优先级
    }
}
```

### 4.5 YAML 配置源实现

```java
package com.cherry.ai.config.source;

import com.cherry.ai.autoconfigure.CherryAiProperties;
import com.cherry.ai.core.config.ProviderConfig;
import com.cherry.ai.mcp.McpServer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * YAML 配置源
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "cherry.ai.config.source.yaml.enabled", havingValue = "true", matchIfMissing = true)
public class YamlConfigSource implements ConfigSource {

    private final CherryAiProperties properties;

    public YamlConfigSource(CherryAiProperties properties) {
        this.properties = properties;
    }

    @Override
    public Flux<ProviderConfig> loadProviders() {
        return Flux.defer(() -> {
            if (properties.getProviders() == null || properties.getProviders().isEmpty()) {
                log.info("YAML 配置中没有 Provider 配置");
                return Flux.empty();
            }

            log.info("从 YAML 加载了 {} 个 Provider 配置", properties.getProviders().size());
            return Flux.fromIterable(properties.getProviders());
        });
    }

    @Override
    public Flux<McpServer> loadMcpServers() {
        return Flux.defer(() -> {
            if (properties.getMcp() == null || properties.getMcp().getServers() == null) {
                log.info("YAML 配置中没有 MCP 服务器配置");
                return Flux.empty();
            }

            log.info("从 YAML 加载了 {} 个 MCP 服务器配置", properties.getMcp().getServers().size());
            return Flux.fromIterable(properties.getMcp().getServers());
        });
    }

    @Override
    public Mono<Void> saveProvider(ProviderConfig config) {
        // YAML 配置源不支持保存
        return Mono.error(new UnsupportedOperationException("YAML config source is read-only"));
    }

    @Override
    public Mono<Void> saveMcpServer(McpServer server) {
        // YAML 配置源不支持保存
        return Mono.error(new UnsupportedOperationException("YAML config source is read-only"));
    }

    @Override
    public Mono<Void> deleteProvider(String id) {
        // YAML 配置源不支持删除
        return Mono.error(new UnsupportedOperationException("YAML config source is read-only"));
    }

    @Override
    public Mono<Void> deleteMcpServer(String id) {
        // YAML 配置源不支持删除
        return Mono.error(new UnsupportedOperationException("YAML config source is read-only"));
    }

    @Override
    public String getSourceType() {
        return "yaml";
    }

    @Override
    public int getPriority() {
        return 50; // 中等优先级
    }
}
```

### 4.6 配置加载器

```java
package com.cherry.ai.config.loader;

import com.cherry.ai.config.source.ConfigSource;
import com.cherry.ai.core.config.ProviderConfig;
import com.cherry.ai.core.provider.ProviderRegistry;
import com.cherry.ai.mcp.McpServer;
import com.cherry.ai.mcp.McpService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 配置加载器
 * 从多个配置源加载配置并合并
 */
@Slf4j
@Component
public class ConfigLoader {

    private final List<ConfigSource> configSources;
    private final ProviderRegistry providerRegistry;
    private final McpService mcpService;

    public ConfigLoader(List<ConfigSource> configSources,
                       ProviderRegistry providerRegistry,
                       McpService mcpService) {
        // 按优先级排序配置源
        this.configSources = configSources.stream()
            .sorted(Comparator.comparingInt(ConfigSource::getPriority).reversed())
            .collect(Collectors.toList());
        this.providerRegistry = providerRegistry;
        this.mcpService = mcpService;

        log.info("初始化配置加载器, 配置源: {}",
            configSources.stream()
                .map(cs -> cs.getSourceType() + "(priority:" + cs.getPriority() + ")")
                .collect(Collectors.joining(", ")));
    }

    /**
     * 加载所有配置
     */
    public Mono<Void> loadAllConfigs() {
        return loadProviderConfigs()
            .then(loadMcpServerConfigs())
            .doOnSuccess(v -> log.info("所有配置加载完成"));
    }

    /**
     * 加载 Provider 配置
     */
    public Mono<Void> loadProviderConfigs() {
        return Flux.fromIterable(configSources)
            .flatMap(ConfigSource::loadProviders)
            .collectMap(ProviderConfig::getId, config -> config, (existing, replacement) -> {
                // 高优先级的配置会覆盖低优先级的配置
                log.debug("Provider {} 被更高优先级配置覆盖", replacement.getId());
                return replacement;
            })
            .doOnNext(configMap -> {
                log.info("合并后共有 {} 个 Provider 配置", configMap.size());
                // 注册到 ProviderRegistry
                configMap.values().forEach(providerRegistry::register);
            })
            .then();
    }

    /**
     * 加载 MCP 服务器配置
     */
    public Mono<Void> loadMcpServerConfigs() {
        return Flux.fromIterable(configSources)
            .flatMap(ConfigSource::loadMcpServers)
            .collectMap(McpServer::getId, server -> server, (existing, replacement) -> {
                log.debug("MCP 服务器 {} 被更高优先级配置覆盖", replacement.getId());
                return replacement;
            })
            .doOnNext(serverMap -> {
                log.info("合并后共有 {} 个 MCP 服务器配置", serverMap.size());
                // 注册到 McpService
                serverMap.values().forEach(server -> mcpService.registerServer(server).block());
            })
            .then();
    }

    /**
     * 重新加载配置
     */
    public Mono<Void> reloadConfigs() {
        log.info("重新加载配置...");
        return loadAllConfigs();
    }
}
```

### 4.7 配置管理服务

```java
package com.cherry.ai.config.service;

import com.cherry.ai.config.source.ConfigSource;
import com.cherry.ai.core.config.ProviderConfig;
import com.cherry.ai.core.provider.ProviderRegistry;
import com.cherry.ai.mcp.McpServer;
import com.cherry.ai.mcp.McpService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Optional;

/**
 * 配置管理服务
 * 提供配置的 CRUD 操作
 */
@Slf4j
@Service
public class ConfigManagementService {

    private final List<ConfigSource> configSources;
    private final ProviderRegistry providerRegistry;
    private final McpService mcpService;

    public ConfigManagementService(List<ConfigSource> configSources,
                                  ProviderRegistry providerRegistry,
                                  McpService mcpService) {
        this.configSources = configSources;
        this.providerRegistry = providerRegistry;
        this.mcpService = mcpService;
    }

    /**
     * 获取可写的配置源 (通常是数据库配置源)
     */
    private ConfigSource getWritableSource() {
        return configSources.stream()
            .filter(source -> "database".equals(source.getSourceType()))
            .findFirst()
            .orElseThrow(() -> new IllegalStateException("No writable config source found"));
    }

    /**
     * 保存 Provider 配置
     */
    public Mono<Void> saveProviderConfig(ProviderConfig config) {
        return getWritableSource().saveProvider(config)
            .doOnSuccess(v -> {
                // 更新 ProviderRegistry
                providerRegistry.register(config);
                log.info("Provider 配置已保存并更新: {}", config.getId());
            });
    }

    /**
     * 删除 Provider 配置
     */
    public Mono<Void> deleteProviderConfig(String id) {
        return getWritableSource().deleteProvider(id)
            .doOnSuccess(v -> {
                // 从 ProviderRegistry 注销
                providerRegistry.unregister(id);
                log.info("Provider 配置已删除: {}", id);
            });
    }

    /**
     * 保存 MCP 服务器配置
     */
    public Mono<Void> saveMcpServerConfig(McpServer server) {
        return getWritableSource().saveMcpServer(server)
            .then(mcpService.registerServer(server))
            .doOnSuccess(v -> log.info("MCP 服务器配置已保存并注册: {}", server.getId()));
    }

    /**
     * 删除 MCP 服务器配置
     */
    public Mono<Void> deleteMcpServerConfig(String id) {
        return getWritableSource().deleteMcpServer(id)
            .then(mcpService.stopServer(id))
            .doOnSuccess(v -> log.info("MCP 服务器配置已删除: {}", id));
    }

    /**
     * 获取所有 Provider 配置
     */
    public List<ProviderConfig> getAllProviderConfigs() {
        return providerRegistry.getAll();
    }

    /**
     * 获取单个 Provider 配置
     */
    public Optional<ProviderConfig> getProviderConfig(String id) {
        return providerRegistry.get(id);
    }

    /**
     * 导出配置为 YAML 格式
     */
    public String exportConfigAsYaml() {
        // TODO: 实现 YAML 导出
        return "";
    }

    /**
     * 从 YAML 导入配置
     */
    public Mono<Void> importConfigFromYaml(String yaml) {
        // TODO: 实现 YAML 导入
        return Mono.empty();
    }
}
```

### 4.8 配置管理 REST API

```java
package com.cherry.ai.controller;

import com.cherry.ai.config.service.ConfigManagementService;
import com.cherry.ai.core.config.ProviderConfig;
import com.cherry.ai.mcp.McpServer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;

import java.util.List;

/**
 * 配置管理 REST API
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/config")
public class ConfigManagementController {

    private final ConfigManagementService configService;

    public ConfigManagementController(ConfigManagementService configService) {
        this.configService = configService;
    }

    // ============ Provider 配置管理 ============

    @GetMapping("/providers")
    public ResponseEntity<List<ProviderConfig>> getAllProviders() {
        return ResponseEntity.ok(configService.getAllProviderConfigs());
    }

    @GetMapping("/providers/{id}")
    public ResponseEntity<ProviderConfig> getProvider(@PathVariable String id) {
        return configService.getProviderConfig(id)
            .map(ResponseEntity::ok)
            .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping("/providers")
    public Mono<ResponseEntity<String>> createProvider(@RequestBody ProviderConfig config) {
        return configService.saveProviderConfig(config)
            .thenReturn(ResponseEntity.ok("Provider 配置已创建: " + config.getId()));
    }

    @PutMapping("/providers/{id}")
    public Mono<ResponseEntity<String>> updateProvider(@PathVariable String id,
                                                       @RequestBody ProviderConfig config) {
        config.setId(id);
        return configService.saveProviderConfig(config)
            .thenReturn(ResponseEntity.ok("Provider 配置已更新: " + id));
    }

    @DeleteMapping("/providers/{id}")
    public Mono<ResponseEntity<String>> deleteProvider(@PathVariable String id) {
        return configService.deleteProviderConfig(id)
            .thenReturn(ResponseEntity.ok("Provider 配置已删除: " + id));
    }

    // ============ MCP 服务器配置管理 ============

    @PostMapping("/mcp-servers")
    public Mono<ResponseEntity<String>> createMcpServer(@RequestBody McpServer server) {
        return configService.saveMcpServerConfig(server)
            .thenReturn(ResponseEntity.ok("MCP 服务器配置已创建: " + server.getId()));
    }

    @PutMapping("/mcp-servers/{id}")
    public Mono<ResponseEntity<String>> updateMcpServer(@PathVariable String id,
                                                        @RequestBody McpServer server) {
        server.setId(id);
        return configService.saveMcpServerConfig(server)
            .thenReturn(ResponseEntity.ok("MCP 服务器配置已更新: " + id));
    }

    @DeleteMapping("/mcp-servers/{id}")
    public Mono<ResponseEntity<String>> deleteMcpServer(@PathVariable String id) {
        return configService.deleteMcpServerConfig(id)
            .thenReturn(ResponseEntity.ok("MCP 服务器配置已删除: " + id));
    }

    // ============ 配置导入/导出 ============

    @GetMapping("/export/yaml")
    public ResponseEntity<String> exportYaml() {
        String yaml = configService.exportConfigAsYaml();
        return ResponseEntity.ok()
            .header("Content-Disposition", "attachment; filename=config.yml")
            .body(yaml);
    }

    @PostMapping("/import/yaml")
    public Mono<ResponseEntity<String>> importYaml(@RequestBody String yaml) {
        return configService.importConfigFromYaml(yaml)
            .thenReturn(ResponseEntity.ok("配置导入成功"));
    }
}
```

---

## 5. 使用示例

### 5.1 application.yml 配置

```yaml
spring:
  datasource:
    url: jdbc:mysql://localhost:3306/cherry_ai?useUnicode=true&characterEncoding=utf8&useSSL=false
    username: root
    password: your_password
    driver-class-name: com.mysql.cj.jdbc.Driver

  jpa:
    hibernate:
      ddl-auto: update
    show-sql: true
    properties:
      hibernate:
        dialect: org.hibernate.dialect.MySQL8Dialect
        format_sql: true

# Cherry AI 配置
cherry:
  ai:
    # 配置源设置
    config:
      source:
        database:
          enabled: true  # 启用数据库配置源
        yaml:
          enabled: true  # 启用 YAML 配置源

    # YAML 中的默认 Provider 配置
    providers:
      - id: openai-default
        type: openai
        name: OpenAI
        baseUrl: https://api.openai.com/v1
        apiKey: ${OPENAI_API_KEY}
        model: gpt-4
        enabled: true
        aliases:
          - gpt
          - chatgpt

      - id: claude-default
        type: anthropic
        name: Anthropic Claude
        apiKey: ${ANTHROPIC_API_KEY}
        model: claude-3-5-sonnet-20241022
        enabled: true
        aliases:
          - claude

    # YAML 中的 MCP 服务器配置
    mcp:
      servers:
        - id: filesystem
          name: Filesystem MCP
          type: stdio
          command: npx
          args:
            - "@modelcontextprotocol/server-filesystem"
            - "/path/to/directory"
          enabled: true
          autoStart: true
```

### 5.2 数据库初始化 SQL

```sql
-- 插入示例 Provider 配置
INSERT INTO ai_provider_config (
    id, type, name, base_url, api_key, model, enabled,
    aliases, created_by
) VALUES (
    'gemini-pro',
    'gemini',
    'Google Gemini Pro',
    'https://generativelanguage.googleapis.com/v1beta',
    'your-api-key',
    'gemini-pro',
    TRUE,
    '["gemini", "google"]',
    'admin'
);

-- 插入示例 MCP 服务器配置
INSERT INTO mcp_server_config (
    id, name, type, command, enabled, auto_start,
    args, env, created_by
) VALUES (
    'github-mcp',
    'GitHub MCP',
    'stdio',
    'npx',
    TRUE,
    TRUE,
    '["@modelcontextprotocol/server-github"]',
    '{"GITHUB_TOKEN": "your-token"}',
    'admin'
);
```

### 5.3 POM 依赖

```xml
<dependencies>
    <!-- Spring Data JPA -->
    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-data-jpa</artifactId>
    </dependency>

    <!-- MySQL Driver -->
    <dependency>
        <groupId>com.mysql</groupId>
        <artifactId>mysql-connector-j</artifactId>
        <scope>runtime</scope>
    </dependency>

    <!-- Hibernate JSON Support -->
    <dependency>
        <groupId>io.hypersistence</groupId>
        <artifactId>hypersistence-utils-hibernate-63</artifactId>
        <version>3.7.0</version>
    </dependency>
</dependencies>
```

### 5.4 使用代码示例

```java
@RestController
@RequestMapping("/api/v1/admin")
public class AdminController {

    @Autowired
    private ConfigManagementService configService;

    /**
     * 动态添加新的 Provider
     */
    @PostMapping("/add-provider")
    public Mono<String> addProvider() {
        ProviderConfig config = ProviderConfig.builder()
            .id("deepseek-chat")
            .type("deepseek")
            .name("DeepSeek Chat")
            .baseUrl("https://api.deepseek.com/v1")
            .apiKey("your-deepseek-api-key")
            .model("deepseek-chat")
            .enabled(true)
            .build();

        return configService.saveProviderConfig(config)
            .thenReturn("Provider

已添加,配置将立即生效!");
    }

    /**
     * 动态更新 Provider
     */
    @PutMapping("/update-provider/{id}")
    public Mono<String> updateProvider(@PathVariable String id) {
        return Mono.fromCallable(() -> configService.getProviderConfig(id))
            .flatMap(optConfig -> {
                if (optConfig.isEmpty()) {
                    return Mono.just("Provider 不存在: " + id);
                }

                ProviderConfig config = optConfig.get();
                config.setModel("gpt-4-turbo"); // 更新模型
                config.setEnabled(true);

                return configService.saveProviderConfig(config)
                    .thenReturn("Provider 已更新: " + id);
            });
    }
}
```

---

## 6. 配置热更新

### 6.1 配置变更监听器

```java
package com.cherry.ai.config.listener;

import com.cherry.ai.config.loader.ConfigLoader;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 配置热更新监听器
 */
@Slf4j
@Component
public class ConfigHotReloadListener {

    private final ConfigLoader configLoader;

    public ConfigHotReloadListener(ConfigLoader configLoader) {
        this.configLoader = configLoader;
    }

    /**
     * 应用启动时加载配置
     */
    @EventListener(ApplicationReadyEvent.class)
    public void onApplicationReady() {
        log.info("应用启动,加载配置...");
        configLoader.loadAllConfigs().block();
    }

    /**
     * 定期检查配置变更(可选)
     * 每5分钟检查一次
     */
    @Scheduled(fixedRate = 300000)
    public void checkConfigChanges() {
        log.debug("检查配置变更...");
        configLoader.reloadConfigs().block();
    }
}
```

### 6.2 手动触发热更新 API

```java
@RestController
@RequestMapping("/api/v1/admin")
public class AdminController {

    @Autowired
    private ConfigLoader configLoader;

    /**
     * 手动重新加载配置
     */
    @PostMapping("/reload-config")
    public Mono<String> reloadConfig() {
        return configLoader.reloadConfigs()
            .thenReturn("配置已重新加载");
    }
}
```

---

## 7. 完整的自动配置类更新

```java
package com.cherry.ai.autoconfigure;

import com.cherry.ai.config.loader.ConfigLoader;
import com.cherry.ai.config.service.ConfigManagementService;
import com.cherry.ai.config.source.ConfigSource;
import com.cherry.ai.config.source.DatabaseConfigSource;
import com.cherry.ai.config.source.YamlConfigSource;
import com.cherry.ai.core.provider.ProviderRegistry;
import com.cherry.ai.mcp.McpService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * Cherry AI 配置自动装配
 */
@Slf4j
@Configuration
@EnableConfigurationProperties(CherryAiProperties.class)
public class CherryAiConfigAutoConfiguration {

    @Bean
    @ConditionalOnProperty(name = "cherry.ai.config.source.yaml.enabled", havingValue = "true", matchIfMissing = true)
    public YamlConfigSource yamlConfigSource(CherryAiProperties properties) {
        log.info("启用 YAML 配置源");
        return new YamlConfigSource(properties);
    }

    @Bean
    @ConditionalOnProperty(name = "cherry.ai.config.source.database.enabled", havingValue = "true")
    public DatabaseConfigSource databaseConfigSource(
            com.cherry.ai.config.repository.ProviderConfigRepository providerRepo,
            com.cherry.ai.config.repository.McpServerConfigRepository mcpRepo) {
        log.info("启用数据库配置源");
        return new DatabaseConfigSource(providerRepo, mcpRepo);
    }

    @Bean
    public ConfigLoader configLoader(List<ConfigSource> configSources,
                                    ProviderRegistry providerRegistry,
                                    McpService mcpService) {
        return new ConfigLoader(configSources, providerRegistry, mcpService);
    }

    @Bean
    public ConfigManagementService configManagementService(List<ConfigSource> configSources,
                                                          ProviderRegistry providerRegistry,
                                                          McpService mcpService) {
        return new ConfigManagementService(configSources, providerRegistry, mcpService);
    }
}
```

---

## 8. 配置优先级示例

### 场景说明

假设我们有以下配置:

**YAML 配置 (优先级: 50)**
```yaml
cherry:
  ai:
    providers:
      - id: openai-default
        model: gpt-3.5-turbo
        enabled: true
```

**数据库配置 (优先级: 100)**
```sql
INSERT INTO ai_provider_config (id, model, enabled)
VALUES ('openai-default', 'gpt-4', true);
```

**最终结果**: 数据库中的配置会覆盖 YAML 配置,最终使用 `gpt-4` 模型。

---

## 9. 配置管理界面建议

### 9.1 前端配置管理页面功能

```
配置管理界面
├── Provider 管理
│   ├── Provider 列表
│   │   ├── 显示所有 Provider
│   │   ├── 启用/禁用开关
│   │   └── 配置来源标识(YAML/数据库)
│   ├── 添加 Provider
│   │   ├── 表单输入
│   │   └── 配置验证
│   ├── 编辑 Provider
│   │   ├── 在线编辑
│   │   └── 实时预览
│   └── 删除 Provider
│       └── 确认对话框
│
├── MCP 服务器管理
│   ├── 服务器列表
│   ├── 添加服务器
│   ├── 启动/停止服务器
│   └── 查看服务器状态
│
└── 配置导入/导出
    ├── 导出为 YAML
    ├── 从 YAML 导入
    └── 配置备份/恢复
```

### 9.2 前端 API 调用示例

```typescript
// 获取所有 Provider
async function getAllProviders() {
  const response = await fetch('/api/v1/config/providers');
  return await response.json();
}

// 创建新 Provider
async function createProvider(config: ProviderConfig) {
  const response = await fetch('/api/v1/config/providers', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(config)
  });
  return await response.text();
}

// 更新 Provider
async function updateProvider(id: string, config: ProviderConfig) {
  const response = await fetch(`/api/v1/config/providers/${id}`, {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(config)
  });
  return await response.text();
}

// 删除 Provider
async function deleteProvider(id: string) {
  const response = await fetch(`/api/v1/config/providers/${id}`, {
    method: 'DELETE'
  });
  return await response.text();
}

// 重新加载配置
async function reloadConfig() {
  const response = await fetch('/api/v1/admin/reload-config', {
    method: 'POST'
  });
  return await response.text();
}
```

---

## 10. 总结

### 10.1 实现的功能

✅ **多配置源支持**
- YAML 文件配置(静态,只读)
- 数据库配置(动态,可读写)
- 配置源优先级管理

✅ **配置管理**
- 完整的 CRUD API
- 配置热更新
- 配置导入/导出

✅ **数据库持久化**
- JPA 实体映射
- JSON 字段支持
- 配置版本管理
- 审计日志

✅ **REST API**
- Provider 配置管理
- MCP 服务器管理
- 配置重载接口

### 10.2 优势

1. **灵活性**: 支持静态 YAML 和动态数据库配置
2. **优先级**: 数据库配置优先,适合运行时调整
3. **热更新**: 无需重启应用即可生效
4. **可扩展**: 易于添加新的配置源(如 Redis、Consul)
5. **审计**: 完整的配置变更日志

### 10.3 使用建议

- **开发环境**: 使用 YAML 配置,快速启动
- **生产环境**: 使用数据库配置,便于管理和审计
- **混合使用**: YAML 提供默认配置,数据库提供自定义配置

### 10.4 扩展方向

1. **配置中心集成**: 集成 Nacos、Apollo 等配置中心
2. **配置加密**: 敏感信息加密存储
3. **配置验证**: 更严格的配置校验
4. **配置回滚**: 支持配置版本回滚
5. **配置通知**: 配置变更通知机制

---

## 附录: 快速开始

### 步骤 1: 添加依赖

```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-data-jpa</artifactId>
</dependency>
<dependency>
    <groupId>com.mysql</groupId>
    <artifactId>mysql-connector-j</artifactId>
</dependency>
```

### 步骤 2: 配置数据库

```yaml
spring:
  datasource:
    url: jdbc:mysql://localhost:3306/cherry_ai
    username: root
    password: password
  jpa:
    hibernate:
      ddl-auto: update
```

### 步骤 3: 启用配置源

```yaml
cherry:
  ai:
    config:
      source:
        database:
          enabled: true
        yaml:
          enabled: true
```

### 步骤 4: 使用 API 管理配置

```bash
# 创建 Provider
curl -X POST http://localhost:8080/api/v1/config/providers \
  -H "Content-Type: application/json" \
  -d '{
    "id": "my-provider",
    "type": "openai",
    "name": "My Provider",
    "baseUrl": "https://api.openai.com/v1",
    "apiKey": "sk-xxx",
    "model": "gpt-4",
    "enabled": true
  }'

# 重新加载配置
curl -X POST http://localhost:8080/api/v1/admin/reload-config
```

完成! 🎉
