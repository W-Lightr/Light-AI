# POM.xml 更新指南

## 当前问题

项目代码中使用了以下依赖,但POM文件中缺少:

### 1. ❌ Reactor Core (响应式编程)
**使用位置:**
- `Mono<T>` 和 `Flux<T>` 在多个服务类中使用
- [`FlexibleAIClient.java`](../light-ai-core/src/main/java/cn/lightr/ai/core/client/FlexibleAIClient.java)
- [`MiddlewareChain.java`](../light-ai-core/src/main/java/cn/lightr/ai/core/middleware/MiddlewareChain.java)
- [`KnowledgeService.java`](../src/main/java/cn/lightr/ai/knowledge/KnowledgeService.java)
- [`McpService.java`](../src/main/java/cn/lightr/ai/mcp/McpService.java)

### 2. ❌ Spring Context (Spring核心)
**使用位置:**
- `@Component` 注解
- `@Service` 注解
- 依赖注入功能

### 3. ❌ SLF4J API (日志)
**使用位置:**
- `@Slf4j` 注解 (Lombok)
- 所有服务类的日志功能

### 4. ❌ Jakarta Annotation API
**使用位置:**
- 可能需要 `@PostConstruct`, `@PreDestroy` 等注解

---

## 需要添加的依赖

在 [`pom.xml`](pom.xml:40) 的 `<dependencies>` 部分添加以下依赖:

### 第一步: 在 spring-boot-autoconfigure 依赖后添加

```xml
<!-- Spring框架核心 (提供@Component, @Service等注解支持) -->
<dependency>
    <groupId>org.springframework</groupId>
    <artifactId>spring-context</artifactId>
</dependency>

<!-- 响应式编程核心 (提供Mono, Flux支持) -->
<dependency>
    <groupId>io.projectreactor</groupId>
    <artifactId>reactor-core</artifactId>
</dependency>
```

### 第二步: 在 spring-ai-openai-spring-boot-starter 依赖后添加

```xml
<!-- SLF4J日志API (Lombok @Slf4j需要) -->
<dependency>
    <groupId>org.slf4j</groupId>
    <artifactId>slf4j-api</artifactId>
</dependency>
```

### 第三步: 在 jakarta.servlet-api 依赖后添加

```xml
<!-- Jakarta注解API (提供@PostConstruct等注解) -->
<dependency>
    <groupId>jakarta.annotation</groupId>
    <artifactId>jakarta.annotation-api</artifactId>
    <scope>provided</scope>
</dependency>
```

### 第四步 (可选): 添加JSON处理支持

```xml
<!-- Jackson JSON处理 (可选) -->
<dependency>
    <groupId>com.fasterxml.jackson.core</groupId>
    <artifactId>jackson-databind</artifactId>
    <optional>true</optional>
</dependency>
```

### 第五步 (推荐): 添加测试依赖

在所有依赖的末尾添加:

```xml
<!-- Spring Boot测试支持 -->
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-test</artifactId>
    <scope>test</scope>
</dependency>

<!-- Reactor测试支持 -->
<dependency>
    <groupId>io.projectreactor</groupId>
    <artifactId>reactor-test</artifactId>
    <scope>test</scope>
</dependency>
```

---

## 完整的更新后的 dependencies 部分

```xml
<dependencies>
    <!-- Spring Boot 自动配置 -->
    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-autoconfigure</artifactId>
        <scope>provided</scope>
    </dependency>

    <!-- Spring框架核心 -->
    <dependency>
        <groupId>org.springframework</groupId>
        <artifactId>spring-context</artifactId>
    </dependency>

    <!-- 响应式编程核心 -->
    <dependency>
        <groupId>io.projectreactor</groupId>
        <artifactId>reactor-core</artifactId>
    </dependency>

    <!-- Spring AI OpenAI Starter -->
    <dependency>
        <groupId>org.springframework.ai</groupId>
        <artifactId>spring-ai-openai-spring-boot-starter</artifactId>
    </dependency>

    <!-- SLF4J日志API -->
    <dependency>
        <groupId>org.slf4j</groupId>
        <artifactId>slf4j-api</artifactId>
    </dependency>

    <!-- Jakarta Servlet API (可选，用于Web环境) -->
    <dependency>
        <groupId>jakarta.servlet</groupId>
        <artifactId>jakarta.servlet-api</artifactId>
        <scope>provided</scope>
    </dependency>

    <!-- Jakarta注解API -->
    <dependency>
        <groupId>jakarta.annotation</groupId>
        <artifactId>jakarta.annotation-api</artifactId>
        <scope>provided</scope>
    </dependency>

    <!-- Jackson JSON处理 (可选) -->
    <dependency>
        <groupId>com.fasterxml.jackson.core</groupId>
        <artifactId>jackson-databind</artifactId>
        <optional>true</optional>
    </dependency>

    <!-- 配置处理器 (可选，生成配置元数据) -->
    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-configuration-processor</artifactId>
        <optional>true</optional>
    </dependency>

    <!-- Lombok -->
    <dependency>
        <groupId>org.projectlombok</groupId>
        <artifactId>lombok</artifactId>
        <scope>provided</scope>
    </dependency>

    <!-- ========== 测试依赖 ========== -->
    
    <!-- Spring Boot测试支持 -->
    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-test</artifactId>
        <scope>test</scope>
    </dependency>

    <!-- Reactor测试支持 -->
    <dependency>
        <groupId>io.projectreactor</groupId>
        <artifactId>reactor-test</artifactId>
        <scope>test</scope>
    </dependency>
</dependencies>
```

---

## 依赖说明

### Scope 说明

| Scope | 说明 | 何时使用 |
|-------|------|---------|
| **compile** (默认) | 编译和运行时都需要,会传递给依赖方 | 核心功能依赖 |
| **provided** | 编译时需要,运行时由容器提供 | 由Spring Boot应用提供的依赖 |
| **optional** | 可选依赖,不会传递给依赖方 | 特定场景才需要的功能 |
| **test** | 仅测试时需要 | 测试框架和工具 |

### 为什么这样设计?

1. **spring-context (compile)**: 
   - 代码中直接使用 `@Component`, `@Service`
   - 必须编译时可用

2. **reactor-core (compile)**:
   - 代码中大量使用 `Mono<T>`, `Flux<T>`
   - 是核心功能,必须包含

3. **slf4j-api (compile)**:
   - Lombok的 `@Slf4j` 需要
   - 日志是基础功能

4. **jakarta.annotation-api (provided)**:
   - Spring Boot应用会提供
   - 避免版本冲突

5. **jackson-databind (optional)**:
   - 不是所有使用者都需要JSON处理
   - 让使用者自己决定

---

## 版本管理

所有这些依赖的版本都由BOM管理,无需指定 `<version>`:

- **Spring相关**: 由 `spring-boot-dependencies` BOM管理
- **Reactor相关**: 由 `spring-boot-dependencies` BOM管理
- **SLF4J**: 由 `spring-boot-dependencies` BOM管理
- **Jackson**: 由 `spring-boot-dependencies` BOM管理

---

## 验证步骤

更新POM后,执行以下命令验证:

### 1. 清理并编译
```bash
mvn clean compile
```

### 2. 查看依赖树
```bash
mvn dependency:tree
```

### 3. 检查依赖冲突
```bash
mvn dependency:analyze
```

### 4. 运行测试
```bash
mvn test
```

---

## 可能的问题和解决方案

### 问题1: 编译错误 - 找不到 Mono/Flux

**原因**: reactor-core依赖未添加

**解决**: 确保添加了 reactor-core 依赖

### 问题2: 运行时错误 - NoClassDefFoundError

**原因**: 某些依赖的scope设置错误

**解决**: 检查依赖的scope,核心依赖应该用默认的compile scope

### 问题3: 日志不工作

**原因**: 缺少 slf4j-api 或日志实现

**解决**: 
- 添加 slf4j-api 依赖
- Spring Boot应用会自动提供 Logback 实现

### 问题4: 依赖冲突

**原因**: 传递依赖版本不一致

**解决**: 使用 `<exclusions>` 排除冲突的传递依赖

---

## 依赖大小影响

添加这些依赖后的大小估算:

| 依赖 | 大小 |
|-----|------|
| spring-context | ~1.2MB |
| reactor-core | ~1.8MB |
| slf4j-api | ~50KB |
| jakarta.annotation-api | ~25KB |
| jackson-databind | ~1.5MB (可选) |
| **新增总计** | **~3MB** (不含可选) |

对于一个Starter来说,这是合理的大小。

---

## 后续优化建议

1. **定期更新依赖版本**
   - 跟随Spring Boot版本更新
   - 关注Spring AI的新版本

2. **监控依赖安全性**
   ```bash
   mvn dependency:check
   ```

3. **精简依赖**
   - 定期review依赖使用情况
   - 移除不再使用的依赖

4. **文档维护**
   - 在README中说明依赖要求
   - 提供依赖说明文档

---

## 下一步行动

- [ ] 切换到Code模式
- [ ] 更新 pom.xml 文件
- [ ] 执行 `mvn clean compile` 验证
- [ ] 检查是否有编译错误
- [ ] 运行现有测试
- [ ] 更新项目文档
