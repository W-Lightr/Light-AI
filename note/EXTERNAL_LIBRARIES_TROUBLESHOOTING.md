# 外部库显示问题排查指南

## 问题描述

你提到"外部库只有一个JDK依赖",这是一个常见的Maven项目配置问题。

---

## 可能的原因

### 1. Maven依赖未下载 ⭐ 最常见

**现象:**
- IDE外部库列表只显示JDK
- 实际上依赖已在POM中定义,但未下载到本地仓库

**原因:**
- Maven尚未执行依赖解析和下载
- 本地Maven仓库缓存问题
- 网络问题导致下载失败

**解决方案:**

#### 方案A: 使用IDE刷新Maven项目

**IntelliJ IDEA:**
```
1. 打开Maven面板 (View -> Tool Windows -> Maven)
2. 点击刷新按钮(圆形箭头图标) 或右键项目选择 "Reload project"
3. 或者使用快捷键: Ctrl+Shift+O (Windows/Linux) 或 Cmd+Shift+I (Mac)
```

**Eclipse:**
```
1. 右键项目
2. Maven -> Update Project
3. 勾选 "Force Update of Snapshots/Releases"
4. 点击OK
```

**VS Code (使用Maven扩展):**
```
1. 打开命令面板 (Ctrl+Shift+P)
2. 输入 "Maven: Update project"
3. 选择你的项目
```

#### 方案B: 使用命令行强制更新

```bash
# 清理项目
mvn clean

# 强制更新依赖
mvn dependency:resolve -U

# 或者直接编译(会自动下载依赖)
mvn compile
```

**参数说明:**
- `-U`: 强制更新快照和发布版本
- `clean`: 清理之前的构建输出
- `dependency:resolve`: 解析并下载所有依赖

---

### 2. Maven配置问题

**原因:**
- settings.xml配置错误
- 仓库URL不可访问
- 代理设置问题

**检查步骤:**

#### 检查Maven仓库配置

查看 `~/.m2/settings.xml` (Windows: `C:\Users\你的用户名\.m2\settings.xml`)

```xml
<settings>
    <mirrors>
        <!-- 使用阿里云镜像(推荐国内用户) -->
        <mirror>
            <id>aliyun</id>
            <mirrorOf>central</mirrorOf>
            <name>Aliyun Maven</name>
            <url>https://maven.aliyun.com/repository/public</url>
        </mirror>
    </mirrors>
</settings>
```

#### 验证Maven配置

```bash
# 查看Maven版本
mvn -version

# 查看有效的settings配置
mvn help:effective-settings

# 查看有效的POM配置
mvn help:effective-pom
```

---

### 3. IDE索引问题

**原因:**
- IDE缓存损坏
- 索引未完成
- 项目结构未正确识别

**解决方案:**

#### IntelliJ IDEA

```
1. File -> Invalidate Caches / Restart
2. 选择 "Invalidate and Restart"
3. 等待IDE重新索引项目
```

#### 重新导入项目

```
1. 关闭项目
2. 删除 .idea 目录(IntelliJ) 或 .project/.classpath文件(Eclipse)
3. 重新导入Maven项目
```

---

### 4. Scope设置问题

**问题分析:**

你的POM中有些依赖使用了特殊的scope:

```xml
<!-- scope=provided: 编译时需要,运行时由容器提供 -->
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-autoconfigure</artifactId>
    <scope>provided</scope>  <!-- 👈 -->
</dependency>

<!-- scope=默认(compile): 编译和运行时都需要 -->
<dependency>
    <groupId>org.springframework</groupId>
    <artifactId>spring-context</artifactId>
    <!-- 没有scope,默认为compile -->
</dependency>
```

**Scope类型说明:**

| Scope | 编译时 | 测试时 | 运行时 | 传递性 | 外部库显示 |
|-------|-------|-------|-------|-------|-----------|
| **compile** (默认) | ✅ | ✅ | ✅ | ✅ | ✅ 显示 |
| **provided** | ✅ | ✅ | ❌ | ❌ | ⚠️ 可能不显示 |
| **runtime** | ❌ | ✅ | ✅ | ✅ | ⚠️ 可能不显示 |
| **test** | ❌ | ✅ | ❌ | ❌ | ❌ 不显示在主代码 |
| **optional** | ✅ | ✅ | ✅ | ❌ | ✅ 显示 |

**注意:**
- `provided` scope的依赖可能在IDE的外部库列表中不显示或显示为灰色
- 这是正常的,因为这些库预期由运行环境提供

---

### 5. 网络和仓库问题

**原因:**
- 无法访问Maven中央仓库
- Spring仓库访问受限
- 网络超时

**解决方案:**

#### 使用国内镜像(推荐)

编辑 `~/.m2/settings.xml`:

```xml
<settings>
    <mirrors>
        <!-- 阿里云公共仓库 -->
        <mirror>
            <id>aliyun-public</id>
            <mirrorOf>*</mirrorOf>
            <name>Aliyun Public</name>
            <url>https://maven.aliyun.com/repository/public</url>
        </mirror>
        
        <!-- 阿里云Spring仓库 -->
        <mirror>
            <id>aliyun-spring</id>
            <mirrorOf>spring-milestones,spring-snapshots</mirrorOf>
            <name>Aliyun Spring</name>
            <url>https://maven.aliyun.com/repository/spring</url>
        </mirror>
    </mirrors>
</settings>
```

#### 或在POM中添加仓库配置

```xml
<repositories>
    <repository>
        <id>spring-milestones</id>
        <name>Spring Milestones</name>
        <url>https://repo.spring.io/milestone</url>
        <snapshots>
            <enabled>false</enabled>
        </snapshots>
    </repository>
    
    <repository>
        <id>spring-snapshots</id>
        <name>Spring Snapshots</name>
        <url>https://repo.spring.io/snapshot</url>
        <releases>
            <enabled>false</enabled>
        </releases>
    </repository>
</repositories>
```

**注意:** Spring AI 1.1.0 可能需要Spring的里程碑仓库

---

## 诊断步骤

### 第1步: 验证POM文件

```bash
# 验证POM语法
mvn validate

# 查看依赖树
mvn dependency:tree
```

**预期输出应该包含:**
```
[INFO] cn.lightr:light-ai:jar:1.0.0
[INFO] +- org.springframework:spring-context:jar:6.x.x:compile
[INFO] +- io.projectreactor:reactor-core:jar:3.x.x:compile
[INFO] +- org.springframework.ai:spring-ai-openai-spring-boot-starter:jar:1.1.0:compile
[INFO] +- org.slf4j:slf4j-api:jar:2.x.x:compile
[INFO] \- ... (其他依赖)
```

### 第2步: 检查本地仓库

```bash
# 查看本地仓库位置
mvn help:evaluate -Dexpression=settings.localRepository -q -DforceStdout

# 检查依赖是否下载
ls ~/.m2/repository/org/springframework/spring-context/
ls ~/.m2/repository/io/projectreactor/reactor-core/
```

### 第3步: 强制重新下载

```bash
# 删除本地仓库缓存(谨慎使用)
rm -rf ~/.m2/repository/*

# 重新下载所有依赖
mvn clean install -U
```

### 第4步: 检查IDE设置

**IntelliJ IDEA:**
```
File -> Settings -> Build, Execution, Deployment -> Build Tools -> Maven
- 检查 "Maven home path" 是否正确
- 检查 "User settings file" 是否指向正确的settings.xml
- 勾选 "Always update snapshots"
```

---

## 完整的修复流程

### 方案1: 快速修复(推荐)

```bash
# 1. 清理项目
mvn clean

# 2. 强制更新并下载依赖
mvn dependency:resolve -U

# 3. 编译项目
mvn compile

# 4. 在IDE中刷新Maven项目
# IntelliJ: Ctrl+Shift+O
# Eclipse: Alt+F5
```

### 方案2: 完全重置(如果方案1无效)

```bash
# 1. 备份项目
# 2. 清理Maven缓存
rm -rf ~/.m2/repository

# 3. 配置国内镜像(如果在国内)
# 编辑 ~/.m2/settings.xml

# 4. 重新构建
mvn clean install -U

# 5. 重新导入IDE项目
# 删除 .idea 或 .project 文件
# 重新导入为Maven项目
```

---

## 验证依赖是否正确加载

### 方法1: Maven命令验证

```bash
# 查看编译classpath
mvn dependency:build-classpath

# 列出所有依赖
mvn dependency:list

# 分析依赖
mvn dependency:analyze
```

### 方法2: 创建测试类验证

创建一个简单的测试类验证依赖是否可用:

```java
package cn.lightr.ai.test;

import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
public class DependencyTest {
    public Mono<String> test() {
        log.info("Testing dependencies");
        return Mono.just("Dependencies are working!");
    }
}
```

如果这个类能编译通过,说明依赖已正确加载。

---

## 常见错误信息和解决方案

### 错误1: "Could not resolve dependencies"

```
[ERROR] Failed to execute goal ... Could not resolve dependencies for project ...
```

**解决:**
- 检查网络连接
- 配置Maven镜像
- 检查依赖坐标是否正确

### 错误2: "Artifact not found"

```
[ERROR] Could not find artifact org.springframework:spring-context:jar:x.x.x
```

**解决:**
- 版本号可能不存在
- 检查BOM版本是否正确
- 尝试更新Maven索引

### 错误3: "Cannot access central"

```
[ERROR] Cannot access central (https://repo.maven.apache.org/maven2)
```

**解决:**
- 网络问题
- 需要配置代理或使用镜像

---

## Spring AI 特殊说明

Spring AI 1.1.0 是一个较新的版本,可能需要特殊配置:

### 添加Spring仓库

在 `pom.xml` 中的 `</dependencies>` 后添加:

```xml
<repositories>
    <repository>
        <id>spring-milestones</id>
        <name>Spring Milestones</name>
        <url>https://repo.spring.io/milestone</url>
    </repository>
</repositories>
```

### 验证Spring AI依赖

```bash
mvn dependency:tree -Dincludes=org.springframework.ai:*
```

---

## 最佳实践建议

1. **定期清理本地仓库**
   ```bash
   mvn dependency:purge-local-repository
   ```

2. **使用Maven Wrapper**
   确保团队使用相同的Maven版本
   ```bash
   mvn wrapper:wrapper
   ```

3. **配置IDE自动刷新**
   让IDE在POM变化时自动刷新依赖

4. **使用依赖分析**
   定期运行 `mvn dependency:analyze` 检查未使用的依赖

---

## 总结

"外部库只有JDK依赖"的问题通常是因为:

1. ✅ **最可能:** Maven依赖未下载 → 刷新Maven项目
2. ✅ **常见:** IDE索引问题 → 重建索引
3. ✅ **网络:** 无法访问仓库 → 配置镜像
4. ⚠️ **配置:** provided scope依赖不显示 → 这是正常的

**快速解决方案:**
```bash
mvn clean compile && [在IDE中刷新Maven项目]
```

如果问题仍然存在,请提供:
- `mvn dependency:tree` 的完整输出
- IDE和Maven版本信息
- 错误日志(如果有)
