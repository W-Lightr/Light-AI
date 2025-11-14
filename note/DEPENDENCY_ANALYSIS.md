# Light-AI 依赖分析文档

## 当前项目使用的技术栈

### 1. 响应式编程 (Reactor)
**使用位置:**
- [`FlexibleAIClient.java`](src/main/java/cn/lightr/ai/core/client/FlexibleAIClient.java:18-19) - `Mono<T>`, `Flux<String>`
- [`MiddlewareChain.java`](src/main/java/cn/lightr/ai/core/middleware/MiddlewareChain.java:3) - `Mono<T>`
- [`KnowledgeService.java`](src/main/java/cn/lightr/ai/knowledge/KnowledgeService.java:5-6) - `Mono<T>`, `Flux<T>`
- [`McpService.java`](src/main/java/cn/lightr/ai/mcp/McpService.java:5-6) - `Mono<T>`, `Flux<T>`

**缺失依赖:**
```xml
<dependency>
    <groupId>io.projectreactor</groupId>
    <artifactId>reactor-core</artifactId>
</dependency>
```

### 2. Spring Framework 核心
**使用位置:**
- `@Component` 注解 - [`FlexibleAIClient.java`](src/main/java/cn/lightr/ai/core/client/FlexibleAIClient.java:30)
- `@Service` 注解 - [`KnowledgeService.java`](src/main/java/cn/lightr/ai/knowledge/KnowledgeService.java:17), [`McpService.java`](src/main/java/cn/lightr/ai/mcp/McpService.java:18)

**缺失依赖:**
```xml
<dependency>
    <groupId>org.springframework</groupId>
    <artifactId>spring-context</artifactId>
</dependency>
```

### 3. Lombok
**使用位置:**
- `@Slf4j` - 所有服务类
- `@Builder`, `@Data` - 数据模型类

**状态:** ✅ 已添加 (scope=provided)

### 4. Spring AI
**使用位置:**
- ChatClient, ChatResponse, Prompt等类

**状态:** ✅ 已添加 (spring-ai-openai-spring-boot-starter)

---

## 完整的依赖清单

### 必需依赖 (compile scope)

#### 1. Reactor Core
```xml
<dependency>
    <groupId>io.projectreactor</groupId>
    <artifactId>reactor-core</artifactId>
</dependency>
```
**作用:** 提供响应式编程支持 (Mono, Flux)

#### 2. Spring Context
```xml
<dependency>
    <groupId>org.springframework</groupId>
    <artifactId>spring-context</artifactId>
</dependency>
```
**作用:** Spring核心容器,提供依赖注入和组件扫描

#### 3. SLF4J API
```xml
<dependency>
    <groupId>org.slf4j</groupId>
    <artifactId>slf4j-api</artifactId>
</dependency>
```
**作用:** 日志门面,Lombok @Slf4j需要

### 可选依赖 (optional scope)

#### 4. Jackson (JSON处理)
```xml
<dependency>
    <groupId>com.fasterxml.jackson.core</groupId>
    <artifactId>jackson-databind</artifactId>
    <optional>true</optional>
</dependency>
```
**作用:** 如果需要JSON序列化/反序列化

#### 5. Spring WebFlux (如果需要响应式Web)
```xml
<dependency>
    <groupId>org.springframework</groupId>
    <artifactId>spring-webflux</artifactId>
    <optional>true</optional>
</dependency>
```
**作用:** 提供响应式Web支持

### Provided依赖

#### 6. Jakarta Annotations
```xml
<dependency>
    <groupId>jakarta.annotation</groupId>
    <artifactId>jakarta.annotation-api</artifactId>
    <scope>provided</scope>
</dependency>
```
**作用:** @PostConstruct, @PreDestroy等注解

### 测试依赖

#### 7. Spring Boot Test
```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-test</artifactId>
    <scope>test</scope>
</dependency>
```

#### 8. Reactor Test
```xml
<dependency>
    <groupId>io.projectreactor</groupId>
    <artifactId>reactor-test</artifactId>
    <scope>test</scope>
</dependency>
```

---

## 依赖管理说明

### 为什么不直接依赖spring-boot-starter-webflux?

1. **这是一个Starter库**: 应该尽量减少传递依赖
2. **不是所有使用者都需要Web功能**: 有些用户可能只在后台任务中使用AI功能
3. **灵活性**: 让使用者自己选择是否需要Web依赖

### Scope说明

- **compile** (默认): 编译和运行时都需要,会传递给依赖方
- **provided**: 编译时需要,运行时由容器提供(如Spring Boot应用)
- **optional**: 可选依赖,不会传递给依赖方
- **test**: 仅测试时需要

### BOM管理的依赖

以下依赖的版本由BOM管理,无需指定version:
- Spring Boot相关依赖 (由spring-boot-dependencies管理)
- Spring AI相关依赖 (由spring-ai-bom管理)
- Reactor相关依赖 (由spring-boot-dependencies管理)

---

## 依赖冲突预防

### 1. 排除传递依赖示例
```xml
<dependency>
    <groupId>some.group</groupId>
    <artifactId>some-artifact</artifactId>
    <exclusions>
        <exclusion>
            <groupId>org.slf4j</groupId>
            <artifactId>slf4j-log4j12</artifactId>
        </exclusion>
    </exclusions>
</dependency>
```

### 2. 统一日志框架
项目使用SLF4J + Logback (Spring Boot默认),确保不引入其他日志实现

---

## 推荐的POM结构

```xml
<dependencies>
    <!-- 1. Spring Boot核心 -->
    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-autoconfigure</artifactId>
        <scope>provided</scope>
    </dependency>

    <!-- 2. Spring框架核心 -->
    <dependency>
        <groupId>org.springframework</groupId>
        <artifactId>spring-context</artifactId>
    </dependency>

    <!-- 3. 响应式编程 -->
    <dependency>
        <groupId>io.projectreactor</groupId>
        <artifactId>reactor-core</artifactId>
    </dependency>

    <!-- 4. Spring AI -->
    <dependency>
        <groupId>org.springframework.ai</groupId>
        <artifactId>spring-ai-openai-spring-boot-starter</artifactId>
    </dependency>

    <!-- 5. 日志 -->
    <dependency>
        <groupId>org.slf4j</groupId>
        <artifactId>slf4j-api</artifactId>
    </dependency>

    <!-- 6. 工具类 -->
    <dependency>
        <groupId>org.projectlombok</groupId>
        <artifactId>lombok</artifactId>
        <scope>provided</scope>
    </dependency>

    <!-- 7. 配置处理 -->
    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-configuration-processor</artifactId>
        <optional>true</optional>
    </dependency>

    <!-- 8. Jakarta APIs (provided) -->
    <dependency>
        <groupId>jakarta.servlet</groupId>
        <artifactId>jakarta.servlet-api</artifactId>
        <scope>provided</scope>
    </dependency>

    <dependency>
        <groupId>jakarta.annotation</groupId>
        <artifactId>jakarta.annotation-api</artifactId>
        <scope>provided</scope>
    </dependency>

    <!-- 9. 可选依赖 -->
    <dependency>
        <groupId>com.fasterxml.jackson.core</groupId>
        <artifactId>jackson-databind</artifactId>
        <optional>true</optional>
    </dependency>

    <!-- 10. 测试依赖 -->
    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-test</artifactId>
        <scope>test</scope>
    </dependency>

    <dependency>
        <groupId>io.projectreactor</groupId>
        <artifactId>reactor-test</artifactId>
        <scope>test</scope>
    </dependency>
</dependencies>
```

---

## 版本兼容性

| 依赖 | 最低版本 | 推荐版本 | 说明 |
|-----|---------|---------|------|
| Java | 17 | 17+ | 项目使用Java 17 |
| Spring Boot | 3.0.0 | 3.5.7 | Spring Boot 3.x系列 |
| Spring AI | 1.0.0-M1 | 1.1.0 | 目前还在快速迭代 |
| Reactor | 3.5.0 | 由BOM管理 | 响应式核心库 |
| Lombok | 1.18.20 | 由BOM管理 | 代码生成工具 |

---

## 依赖大小分析

| 依赖组 | 大小(约) | 说明 |
|-------|---------|------|
| spring-boot-autoconfigure | ~1.5MB | Spring Boot自动配置 |
| spring-context | ~1.2MB | Spring核心 |
| reactor-core | ~1.8MB | 响应式编程 |
| spring-ai-openai | ~500KB | Spring AI核心 |
| slf4j-api | ~50KB | 日志接口 |
| lombok | 编译时 | 不影响运行时 |
| **总计** | **~5MB** | Starter本身很轻量 |

---

## 常见问题

### Q1: 为什么Reactor依赖没有被Spring AI Starter自动引入?

A: Spring AI的某些starter可能没有强制依赖reactor-core,因为不是所有场景都需要响应式。但我们的实现大量使用了Mono/Flux,所以必须显式添加。

### Q2: 需要添加spring-webflux吗?

A: 不需要。除非你要实现响应式的Web Controller。对于一个Starter来说,应该让使用者自己决定是否添加Web依赖。

### Q3: 为什么spring-context是必需的?

A: 因为代码中使用了@Component和@Service注解,这些需要Spring容器支持。

### Q4: 日志依赖如何处理?

A: 使用SLF4J API即可,具体实现(如Logback)由Spring Boot应用提供。

---

## 下一步行动

1. ✅ 识别缺失依赖
2. ⬜ 更新pom.xml添加必需依赖
3. ⬜ 验证编译通过
4. ⬜ 运行测试验证功能
5. ⬜ 检查依赖冲突
6. ⬜ 优化依赖配置
