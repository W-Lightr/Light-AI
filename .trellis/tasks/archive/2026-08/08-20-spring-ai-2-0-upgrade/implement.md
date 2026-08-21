# Spring AI 2.0 + Spring Boot 4.0 升级 — 执行计划

## 前置准备

- [ ] 确认版本锁定：Spring AI 2.0.0 / Spring Boot 4.0.7（已核实，无需再确认）
- [ ] 建分支 `upgrade/spring-ai-2-0`（基于 master）
- [ ] 记录升级前基线：`mvn clean install` 全绿（当前 1.1.4）

## 阶段 1 — 依赖升级

- [ ] `light-ai-dependencies/pom.xml`：`spring-ai.version` → 2.0.0，`spring-boot.version` → 4.0.7，删除 `spring-ai-zhipuai`
- [ ] 核对/调整 BOM 内各坐标（openai / anthropic / mcp / mcp-annotations / starter-model-chat-memory），移除 `org.springaicommunity:mcp-annotations`
- [ ] `mvn -N validate` + `mvn -DskipTests compile` 收集**编译错误清单**
- 验证：`mvn -N dependency:tree -Dincludes=org.springframework.ai,org.springframework.boot` 确认解析版本

## 阶段 2 — 自动迁移（OpenRewrite）

- [ ] 运行官方 recipe：`M3MigrateMcpAnnotations` + `M3MigrateMcpClientCustomizer`（命令见 design.md §3.5）
- [ ] `git diff` 审查自动改动，确认 import/依赖改写符合预期
- 验证：改动文件列表与预期一致（mcp client/server 的 annotation import、customizer）

## 阶段 3 — 编译修复（循环：编译 → 修 → 再编译）

顺序：mcp → core → agent → chat-memory，每个模块修复完即提交 checkpoint。

### 3.1 mcp-client / mcp-server
- [ ] 注解 import 迁移（recipe 未覆盖的补全）
- [ ] Customizer 合并重构（`McpAsyncClientConfigurer`/`McpSyncClientConfigurer` → `McpClientCustomizer<TransportBuilder>`）
- [ ] transport 坐标（`mcp-spring-webmvc`）同步
- [ ] SDK 2.0 类型适配（`CreateMessageRequest.maxTokens` 等）
- [ ] `annotation.spring.*` 内部类核对与修复（最大风险点）
- [ ] 服务端工具校验开关核对（`@McpTool` 默认兼容）

### 3.2 core
- [ ] 移除 zhipuai（ReasoningConstants / AIEngineFactory / ChatOptionsBuilder）
- [ ] Anthropic builder 化、`SimpleApiKey` 核对
- [ ] `ChatOptionsBuilder` OpenAI 分支 API 核对（toolCallbacks/toolContext/internalToolExecutionEnabled/reasoningEffort/extraBody）
- [ ] `SpringAIEngine` ChatModel 直连路径编译核对

### 3.3 agent
- [ ] `SyncMcpToolCallbackProvider`/`AsyncMcpToolCallbackProvider` 注入核对
- [ ] `internalToolExecutionEnabled(false)` 手动工具执行分支行为验证准备
- [ ] ToolCallback / @Tool / ToolDefinition 包路径、异常类型核对

### 3.4 chat-memory
- [ ] starter 坐标与包名核对，自研封装适配

- 验证：`mvn clean install` 全绿（含测试编译）

## 阶段 4 — 运行验证

- [ ] OpenAI：普通 chat / 流式 / 工具调用（internalToolExecutionEnabled 行为）冒烟
- [ ] Anthropic：普通 chat / 流式 / 工具调用冒烟
- [ ] MCP client：连接真实 MCP server，工具发现 + sync/async 调用 + 变更事件
- [ ] MCP server：@McpTool 注解扫描 + 工具注册
- [ ] chat-memory：多轮记忆 + 历史限流
- [ ] agent：ReAct/Dyna 工具调用（含手动执行分支）行为一致
- [ ] 对外 API 签名兼容性检查（对比升级前公共类/方法签名）
- 验证：每个冒烟项一个最小可执行用例；API 兼容用 `javap` 或编译期引用检查

## 阶段 5 — 收尾

- [ ] 工程版本升 2.0.0，CHANGELOG / README 更新（含 zhipuai 移除说明、配置变更说明）
- [ ] 更新 spec（`python ./.trellis/scripts/task.py update-spec` 流程）
- [ ] 发布到私有仓库 jwzh（`mvn deploy`）
- [ ] 归档任务（`task.py archive`）
- [ ] 确认后合并/推送分支

## 回滚点

| 检查点 | 回滚操作 |
|---|---|
| 阶段 1 后 | 恢复 dependencies pom，git checkout 基线 |
| 阶段 3 每模块 checkpoint 后 | git checkout 该 checkpoint |
| 阶段 4 发现运行时问题 | 修复或回退最近 checkpoint |
| 阶段 5 发布失败 | 不影响 master，修复后重发 |

## 主要风险与对策

| 风险 | 对策 |
|---|---|
| Spring Boot 4 / Framework 7 基线迁移量大 | 单独隔离在升级分支；按模块小步提交 |
| `annotation.spring.*` 内部类在 2.0 结构变化 | 阶段 3.1 优先做，最早暴露问题 |
| Anthropic 官方 SDK 化后配置差异 | 对照官方 anthropic-* 文档核对 builder |
| `internalToolExecutionEnabled(false)` 行为变化 | 阶段 4 单独用例验证，必要时调整 agent 手动工具执行逻辑 |
