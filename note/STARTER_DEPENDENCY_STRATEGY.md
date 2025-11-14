
# Spring Boot Starter 依赖策略指南

## 核心问题

**"开发Starter时,能否依赖其他Starter?"**

答案:**可以,但需要谨慎考虑**

---

## Starter依赖的两种策略

### 策略1️⃣: 依赖其他Starter (简单但有限制)

#### 优点
✅ 开发简单快速
✅ 自动获得完整的自动配置
✅ 无需重复配置

#### 缺点
❌ 传递依赖过多,用户可能不需要所有功能
❌ 失去灵活性,无法精细控制
❌ 可能引入配置冲突
❌ 增加最终应用的依赖体积

#### 示例:当前的方式
```xml
<!-- 依赖整个OpenAI Starter -->
<dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-openai-spring-boot-starter</artifactId>
</dependency>
```

**这会引入什么:**
- spring-ai-openai (核心)
- spring-boot-starter (包含大量Spring Boot基础设施)
- spring-boot-autoconfigure
- spring-boot-starter-logging
- jackson-databind
- 其他传递依赖...

---

### 策略2️⃣: 只依赖核心库 (推荐,更专业) ⭐

#### 优点
✅ 精确控制依赖
✅ 减少传递依赖
✅ 更灵活的配置
✅ 避免版本冲突
✅ 用户可以选择需要的功能

#### 缺点
⚠️ 需要更多开发工作
⚠️ 需要手动配置Bean
⚠️ 需要深入理解底层库

#### 示例:推荐的方式
```xml
<!-- 只依赖核心库,不依赖starter -->
<dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-openai</artifactId>
</dependency>

<!-- 如果需要图像功能 -->
<dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-stability-ai</artifactId>
    <optional>true</optional>
</dependency>

<!-- 如果需要嵌入功能 -->
<dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-transformers</artifactId>
    <optional>true</optional>
</dependency>
```

---

## 为什么专业的Starter不依赖其他Starter?

### 1. 职责分离原则

**Starter的职责:**
- 提供自动配置
- 管理Bean创建
- 提供默认配置

**不应该:**
- 强制引入完整的技术栈
- 为用户做所有决策

### 2. 依赖传递问题

#### 场景分析

用户应用:
```
MyApp
  └─ light-ai-starter (你的starter)
       └─ spring-ai-openai-spring-boot-starter
            ├─ spring-boot-starter (传递)
            ├─ spring-boot-starter-logging (传递)
            ├─ jackson-databind (传递)
            └─ ... (更多传递依赖)
```

**问题:**
- 如果用户已经有 `spring-boot-starter-web`,会不会冲突?
- 如果用户想用 log4j2 而不是 logback 怎么办?
- 如果用户不需要Jackson怎么办?

### 3. 真实案例:Spring Cloud

Spring Cloud的各个组件都是Starter,但它们:
- ✅ 只依赖必需的核心库
- ✅ 使用 `optional` 标记可选功能
- ✅ 让用户自己选择需要的功能

---

## 针对你的项目的建议

### 当前依赖结构

```xml
<dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-openai-spring-boot-starter</artifactId>
</dependency>
```

### 推荐改为

```xml
<!-- 核心:OpenAI客户端 -->
<dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-openai</artifactId>
</dependency>

<!-- 可选:图像生成(DALL-E在openai包中) -->
<!-- 如果spring-ai-openai已包含,无需额外依赖 -->

<!-- 可选:其他AI提供商 -->
<dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-azure-openai</artifactId>
    <optional>true</optional>
</dependency>

<dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-ollama</artifactId>
    <optional>true</optional>
</dependency>

<!-- 可选:向量数据库 -->
<dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-pgvector-store</artifactId>
    <optional>true</optional>
</dependency>

<dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-redis-store</artifactId>
    <optional>true</optional>
</dependency>
```

---

## 实施步骤

### 第1步:分析spring-ai-openai-starter包含什么

查看它的POM:
```bash
mvn dependency:tree -Dincludes=org.springframework.ai:spring-ai-openai-spring-boot-starter
```

### 第2步:提取核心依赖

只保留你**真正需要**的:
- `spring-ai-openai` (核心OpenAI客户端)
- `spring-ai-retry` (如果需要重试机制)

### 第3步:自己实现自动配置

不要依赖别人的自动配置,创建自己的:

```java
@Configuration
@ConditionalOnClass(OpenAiChatModel.class)
@EnableConfigurationProperties(LightrAiProperties.class)
public class LightrAiAutoConfiguration {
    
    @Bean
    @ConditionalOnMissingBean
    public OpenAiChatModel openAiChatModel(LightrAiProperties properties) {
        // 根据你的配置创建ChatModel
        return OpenAiChatModel.builder()
            .apiKey(properties.getApiKey())
            .model(properties.getChat().getModel())
            .temperature(properties.getChat().getTemperature())
            .build();
    }
    
    @Bean
    @ConditionalOnMissingBean
    public ChatClient chatClient(OpenAiChatModel chatModel) {
        return ChatClient.builder(chatModel).build();
    }
}
```

---

## 依赖范围(Scope)策略

### compile (默认)
用于核心功能依赖
```xml
<dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-openai</artifactId>
    <!-- compile scope,会传递给使用者 -->
</dependency>
```

### optional
用于可选功能
```xml
<dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-azure-openai</artifactId>
    <optional>true</optional>  <!-- 不会传递 -->
</dependency>
```

**使用者需要显式添加:**
```xml
<!-- 用户的pom.xml -->
<dependency>
    <groupId>cn.lightr</groupId>
    <artifactId>light-ai</artifactId>
</dependency>

<!-- 如果要用Azure,用户需要自己添加 -->
<dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-azure-openai</artifactId>
</dependency>
```

### provided
由使用者的环境提供
```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-autoconfigure</artifactId>
    <scope>provided</scope>
</dependency>
```

---

## 最佳实践对比

### ❌ 不好的做法
```xml
<!-- 依赖过多的starter -->
<dependencies>
    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-web</artifactId>
    </dependency>
    <dependency>
        <groupId>org.springframework.ai</groupId>
        <artifactId>spring-ai-openai-spring-boot-starter</artifactId>
    </dependency>
    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-data-jpa</artifactId>
    </dependency>
</dependencies>
```

**问题:**
- 用户可能不需要Web功能
- 用户可能不需要JPA
- 强制引入大量依赖

### ✅ 好的做法
```xml
<dependencies>
    <!-- 只依赖核心 -->
    <dependency>
        <groupId>org.springframework</groupId>
        <artifactId>spring-context</artifactId>
    </dependency>
    
    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-autoconfigure</artifactId>
        <scope>provided</scope>
    </dependency>
    
    <dependency>
        <groupId>org.springframework.ai</groupId>
        <artifactId>spring-ai-openai</artifactId>
    </dependency>
    
    <!-- 可选功能 -->
    <dependency>
        <groupId>org.springframework.ai</groupId>
        <artifactId>spring-ai-azure-openai</artifactId>
        <optional>true</optional>
    </dependency>
</dependencies>
```

---

## 实际项目示例

### Spring Cloud Netflix Eureka Starter

```xml
<!-- 它的依赖策略 -->
<dependencies>
    <!-- 核心 -->
    <dependency>
        <groupId>com.netflix.eureka</groupId>
        <artifactId>eureka-client</artifactId>
    </dependency>
    
    <!-- Spring Boot自动配置 -->
    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-autoconfigure</artifactId>
    </dependency>
    
    <!-- 不依赖 spring-boot-starter-web! -->
    <!-- 让用户自己选择 -->
</dependencies>
```

### MyBatis Spring Boot Starter

```xml
<dependencies>
    <!-- 只依赖核心 -->
    <dependency>
        <groupId>org.mybatis</groupId>
        <artifactId>mybatis</artifactId>
    </dependency>
    
    <dependency>
        <groupId>org.mybatis</groupId>
        <artifactId>mybatis-spring</artifactId>
    </dependency>
    
    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-autoconfigure</artifactId>
    </dependency>
    
    <!-- 不包含数据库驱动 -->
    <!-- 让用户自己选择MySQL/PostgreSQL等 -->
</dependencies>
```

---

## 你的项目应该如何做

### 建议的POM结构

```xml
<dependencies>
    <!-- ===== Spring Boot核心 ===== -->
    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-autoconfigure</artifactId>
        <scope>provided</scope>
    </dependency>
    
    <dependency>
        <groupId>org.springframework</groupId>
        <artifactId>spring-context</artifactId>
    </dependency>
    
    <!-- ===== 响应式支持 ===== -->
    <dependency>
        <groupId>io.projectreactor</groupId>
        <artifactId>reactor-core</artifactId>
    </dependency>
    
    <!-- ===== Spring AI核心(不是starter!) ===== -->
    <dependency>
        <groupId>org.springframework.ai</groupId>
        <artifactId>spring-ai-openai</artifactId>
    </dependency>
    
    <!-- ===== 可选:其他AI提供商 ===== -->
    <dependency>
        <groupId>org.springframework.ai</groupId>
        <artifactId>spring-ai-azure-openai</artifactId>
        <optional>true</optional>
    </dependency>
    
    <dependency>
        <groupId>org.springframework.ai</groupId>
        <artifactId>spring-ai-ollama</artifactId>
        <optional>true</optional>
    </dependency>
    
    <!-- ===== 可选:向量存储 ===== -->
    <dependency>
        <groupId>org.springframework.ai</groupId>
        <artifactId>spring-ai-pgvector-store</artifactId>
        <optional>true</optional>
    </dependency>
    
    <!-- ===== 工具类 ===== -->
    <dependency>
        <groupId>org.projectlombok</groupId>
        <artifactId>lombok</artifactId>
        <scope>provided</scope>
    </dependency>
    
    <dependency>
        <groupId>org.slf4j</groupId>
        <artifactId>slf4j-api</artifactId>
    </dependency>
</dependencies>
```

### 自动配置策略

```java
@Configuration
@ConditionalOnClass(OpenAiChatModel.class)
@EnableConfigurationProperties(LightrAiProperties.class)
public class LightrAiAutoConfiguration {
    
    // OpenAI配置
    @Configuration
    @ConditionalOnProperty(prefix = "lightr.ai", name = "provider", havingValue = "openai", matchIfMissing = true)
    static class OpenAiConfiguration {
        @Bean
        @ConditionalOnMissingBean
        public OpenAiChatModel openAiChatModel(LightrAiProperties properties) {
            // 创建OpenAI客户端
        }
    }
    
    // Azure OpenAI配置
    @Configuration
    @ConditionalOnClass(name = "org.springframework.ai.azure.openai.AzureOpenAiChatModel")
    @ConditionalOnProperty(prefix = "lightr.ai", name = "provider", havingValue = "azure")
    static class AzureOpenAiConfiguration {
        @Bean
        @ConditionalOnMissingBean
        public AzureOpenAiChatModel azureOpenAiChatModel(LightrAiProperties properties) {
            // 创建Azure客户端
        }
    }
}
```

---

## 迁移步骤

### 第1步:移除starter依赖

```diff
- <dependency>
-     <groupId>org.springframework.ai</groupId>
-     <artifactId>spring-ai-openai-spring-boot-starter</artifactId>
- </dependency>

+ <dependency>
+     <groupId>org.springframework.ai</groupId>
+     <artifactId>spring-ai-openai</artifactId>
+ </dependency>
```

### 第2步:添加自己的自动配置

创建 `LightrAiAutoConfiguration.java`

### 第3步:注册自动配置

在 `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`:
```
cn.lightr.ai.config.LightrAiAutoConfiguration
```

### 第4步:测试

```bash
mvn clean compile
mvn dependency:tree
```

---

## 总结

### 问题答案

**"开发Starter时能否依赖其他Starter?"**

✅ 
