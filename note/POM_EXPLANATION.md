# POM 文件详细说明

## 项目基本信息

```xml
<groupId>cn.lightr</groupId>
<artifactId>light-ai-spring-boot-starter</artifactId>
<version>1.0.0-SNAPSHOT</version>
<packaging>jar</packaging>
```

- **groupId**: 项目的组织标识，使用域名反转格式 `cn.lightr`
- **artifactId**: 项目的唯一标识符，遵循Spring Boot Starter命名规范
- **version**: 当前版本号，`SNAPSHOT`表示开发版本
- **packaging**: 打包类型为JAR，这是Spring Boot Starter的标准格式

## 项目属性

```xml
<properties>
    <java.version>17</java.version>
    <maven.compiler.source>17</maven.compiler.source>
    <maven.compiler.target>17</maven.compiler.target>
    <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
    
    <spring-boot.version>3.4.1</spring-boot.version>
    <spring-ai.version>1.0.0-M5</spring-ai.version>
</properties>
```

### Java版本配置
- **java.version**: 指定Java版本为17（Spring Boot 3.x最低要求）
- **maven.compiler.source/target**: Maven编译器使用Java 17
- **project.build.sourceEncoding**: 源代码编码为UTF-8

### 依赖版本管理
- **spring-boot.version**: Spring Boot版本，选择3.4.1（稳定版本）
- **spring-ai.version**: Spring AI版本，使用1.0.0-M5里程碑版本

## 依赖管理 (dependencyManagement)

```xml
<dependencyManagement>
    <dependencies>
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-dependencies</artifactId>
            <version>${spring-boot.version}</version>
            <type>pom</type>
            <scope>import</scope>
        </dependency>
        
        <dependency>
            <groupId>org.springframework.ai</groupId>
            <artifactId>spring-ai-bom</artifactId>
            <version>${spring-ai.version}</version>
            <type>pom</type>
            <scope>import</scope>
        </dependency>
    </dependencies>
</dependencyManagement>
```

### Spring Boot Dependencies BOM
- **作用**: 导入Spring Boot的依赖版本管理
- **好处**: 
  - 自动管理Spring生态所有组件的版本
  - 确保版本兼容性
  - 无需为每个Spring依赖指定版本号

### Spring AI BOM
- **作用**: 导入Spring AI的依赖版本管理
- **好处**:
  - 统一管理Spring AI相关依赖版本
  - 确保Spring AI组件之间的版本一致性

## 核心依赖 (dependencies)

### 1. Spring Framework 核心依赖

```xml
<dependency>
    <groupId>org.springframework</groupId>
    <artifactId>spring-context</artifactId>
</dependency>
```

**作用**: 
- 提供Spring IoC容器功能
- 支持依赖注入、Bean管理、配置管理
- 这是Spring框架的核心依赖

**为什么需要**:
- 我们的Starter需要使用`@Component`、`@Autowired`等注解
- 需要Spring的Bean生命周期管理

### 2. Spring Boot 自动配置

```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-autoconfigure</artifactId>
</dependency>
```

**作用**:
- 提供Spring Boot自动配置机制
- 支持`@Configuration`、`@ConditionalOnClass`等注解
- 支持`application.yml`配置绑定

**为什么需要**:
- 实现Starter的自动配置功能
- 让用户无需手动配置Bean即可使用

### 3. Spring Boot 配置处理器

```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-configuration-processor</artifactId>
    <optional>true</optional>
</dependency>
```

**作用**:
- 生成配置元数据文件（spring-configuration-metadata.json）
- 为IDE提供配置提示和自动完成

**为什么optional**:
- 只在编译时需要
- 运行时不需要
- 不会传递给使用方

**效果**:
```yaml
lightr:
  ai:
    providers:  # IDE会提供自动完成提示
      - id:     # 会显示属性说明
```

### 4. Reactor Core (响应式编程)

```xml
<dependency>
    <groupId>io.projectreactor</groupId>
    <artifactId>reactor-core</artifactId>
</dependency>
```

**作用**:
- 提供响应式编程支持（Mono、Flux）
- 支持异步、非阻塞操作
- 支持流式数据处理

**为什么需要**:
```java
// 异步聊天
Mono<ChatMessage> chat(ChatRequest request);

// 流式输出
Flux<String> chatStream(ChatRequest request);
```

**优势**:
- 高性能、高并发
- 支持背压（backpressure）
- 与Spring生态集成良好

### 5. Lombok

```xml
<dependency>
    <groupId>org.projectlombok</groupId>
    <artifactId>lombok</artifactId>
    <optional>true</optional>
</dependency>
```

**作用**:
- 通过注解自动生成样板代码
- 减少代码量，提高可读性

**常用注解**:
```java
@Data              // 生成getter/setter/toString/equals/hashCode
@Builder           // 生成Builder模式代码
@Slf4j             // 生成日志对象
@AllArgsConstructor // 生成全参构造函数
@NoArgsConstructor  // 生成无参构造函数
```

**为什么optional**:
- 只在编译时需要
- 编译后已生成对应代码
- 不需要传递给使用方

### 6. SLF4J API (日志门面)

```xml
<dependency>
    <groupId>org.slf4j</groupId>
    <artifactId>slf4j-api</artifactId>
</dependency>
```

**作用**:
- 提供统一的日志接口
- 解耦日志实现（Logback、Log4j2等）

**使用方式**:
```java
@Slf4j
public class MyClass {
    public void method() {
        log.info("日志信息");
        log.error("错误信息", exception);
    }
}
```

**为什么不指定日志实现**:
- 让使用方决定使用哪个日志框架
- Spring Boot默认使用Logback
- 避免日志冲突

### 7. Spring AI OpenAI

```xml
<dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-openai</artifactId>
    <optional>true</optional>
</dependency>
```

**作用**:
- 提供OpenAI API的集成
- 包含ChatModel、ImageModel等抽象
- 提供OpenAI特定的实现

**为什么optional**:
- 只是多种AI引擎之一
- 用户可能使用自定义引擎
- 不强制依赖Spring AI

**设计理念**:
```
LightAIClient (统一入口)
    ↓
AIEngine (抽象接口)
    ↓
├── SpringAIEngine (可选，需要这个依赖)
├── CustomEngine (不需要这个依赖)
└── OpenAISDKEngine (不需要这个依赖)
```

### 8. Jackson (JSON处理)

```xml
<dependency>
    <groupId>com.fasterxml.jackson.core</groupId>
    <artifactId>jackson-databind</artifactId>
</dependency>
```

**作用**:
- JSON序列化/反序列化
- 配置文件解析
- API响应处理

**使用场景**:
```java
// 解析AI响应
ChatMessage message = objectMapper.readValue(json, ChatMessage.class);

// 序列化请求
String json = objectMapper.writeValueAsString(request);

// 配置绑定
@ConfigurationProperties(prefix = "lightr.ai")
public class LightAIProperties {
    private List<ProviderConfig> providers; // 自动从YAML解析
}
```

### 9. Spring Boot Starter Test (测试依赖)

```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-test</artifactId>
    <scope>test</scope>
</dependency>
```

**作用**:
- 提供测试框架（JUnit 5、Mockito、AssertJ等）
- 支持Spring Boot测试注解
- 提供测试工具类

**scope=test**:
- 只在测试阶段使用
- 不会打包到最终JAR
- 不会传递给使用方

**包含的框架**:
- JUnit 5: 测试框架
- Mockito: Mock框架
- AssertJ: 断言库
- Spring Test: Spring测试支持

### 10. Reactor Test (响应式测试)

```xml
<dependency>
    <groupId>io.projectreactor</groupId>
    <artifactId>reactor-test</artifactId>
    <scope>test</scope>
</dependency>
```

**作用**:
- 测试响应式代码（Mono、Flux）
- 提供StepVerifier等测试工具

**使用示例**:
```java
@Test
void testChat() {
    Mono<ChatMessage> result = client.chat(request);
    
    StepVerifier.create(result)
        .assertNext(message -> {
            assertThat(message.getContent()).isNotNull();
        })
        .verifyComplete();
}
```

## 依赖关系图

```
light-ai-spring-boot-starter
│
├── Spring Framework 核心
│   ├── spring-context (IoC容器)
│   └── spring-boot-autoconfigure (自动配置)
│
├── 响应式编程
│   └── reactor-core (Mono/Flux)
│
├── 日志
│   └── slf4j-api (日志门面)
│
├── 工具库
│   ├── lombok (代码生成)
│   └── jackson-databind (JSON处理)
│
├── AI引擎 (可选)
│   └── spring-ai-openai (Spring AI集成)
│
└── 测试
    ├── spring-boot-starter-test
    └── reactor-test
```

## 依赖策略说明

### 1. 必需依赖 (compile scope)
- spring-context
- spring-boot-autoconfigure
- reactor-core
- slf4j-api
- jackson-databind

**原因**: 这些是框架核心功能必须的依赖

### 2. 可选依赖 (optional=true)
- spring-boot-configuration-processor
- lombok
- spring-ai-openai

**原因**: 
- configuration-processor: 只在开发时需要
- lombok: 编译后不需要
- spring-ai-openai: 只是一种可选的引擎实现

### 3. 测试依赖 (scope=test)
- spring-boot-starter-test
- reactor-test

**原因**: 只在测试时使用，不会打包到产品

## Starter最佳实践

### 1. 依赖传递控制
```xml
<!-- ✅ 必需的传递给用户 -->
<dependency>
    <groupId>reactor-core</groupId>
    <artifactId>reactor-core</artifactId>
</dependency>

<!-- ✅ 可选的不传递 -->
<dependency>
    <groupId>spring-ai-openai</groupId>
    <artifactId>spring-ai-openai</artifactId>
    <optional>true</optional>
</dependency>
```

### 2. BOM管理
```xml
<!-- ✅ 使用BOM统一管理版本 -->
<dependencyManagement>
    <dependencies>
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-dependencies</artifactId>
            <type>pom</type>
            <scope>import</scope>
        </dependency>
    </dependencies>
</dependencyManagement>

<!-- ✅ 依赖不需要指定版本 -->
<dependency>
    <groupId>org.springframework</groupId>
    <artifactId>spring-context</artifactId>
    <!-- 版本由BOM管理 -->
</dependency>
```

### 3. 最小依赖原则
- 只依赖真正需要的库
- 避免传递不必要的依赖
- 让用户有选择权

## 总结

这个POM文件的设计遵循了以下原则：

1. **最小化必需依赖**: 只将核心依赖设为必需
2. **可选依赖**: 将特定实现设为可选，增加灵活性
3. **BOM管理**: 使用BOM统一管理版本，避免冲突
4. **清晰的scope**: 正确设置依赖范围，避免污染用户项目
5. **Spring Boot规范**: 遵循Spring Boot Starter开发规范

这样的设计使得Starter既功能完整，又足够灵活，用户可以根据需要选择使用哪些功能。
