# Spring AI 2.0 + Spring Boot 4.0 升级

## Goal

将 light-ai 项目（当前 Spring AI 1.1.4 / Spring Boot 3.5.7 / Java 17）升级到 **Spring AI 2.0.0 + Spring Boot 4.0.7**，适配 2.0 破坏性变更，移除 zhipuai 支持，**仅保留 OpenAI 与 Anthropic 两个 Provider**，保持对外 API（cn.lightr.ai.*）与现有功能不变。

## Background

- 官方升级指南：https://docs.spring.io/spring-ai/reference/upgrade-notes.html
- Spring AI 2.0.0 构建基线为 Spring Boot 4.x / Spring Framework 7，因此本次需一并升级 Spring Boot
- `spring-ai-zhipuai` 未进入 2.0 GA（最高版本 2.0.0-M4），zhipuai 无法随 2.0 保留，需移除
- 项目源码已核对：全部走 `ChatModel.call(Prompt)` 直连，**未使用 ChatClient API**（不受 ChatClient `.options()` builder 破坏点影响）

## Requirements

- 依赖基线升级：`spring-ai` 1.1.4 → **2.0.0**；`spring-boot` 3.5.7 → **4.0.7**
- 移除 zhipuai：删除 core 中全部 zhipuai 依赖、import、分支（涉及 `ReasoningConstants` / `AIEngineFactory` / `ChatOptionsBuilder` 三个文件）
- Provider 仅保留 **OpenAI + Anthropic**，且两个 Provider 的引擎创建、普通 chat、流式 chat、工具调用能力与 1.1.4 行为一致
- 适配 Spring AI 2.0 破坏性变更：
  - MCP 注解包迁移 `org.springaicommunity.mcp.annotation.*` → `org.springframework.ai.mcp.annotation.*`
  - MCP Client Customizer 合并 `McpAsyncClientCustomizer`/`McpSyncClientCustomizer` → `McpClientCustomizer`
  - MCP Java SDK 1.1.x → 2.0.0 类型变更（如 `CreateMessageRequest.maxTokens` 必填）
  - Anthropic 迁移官方 Java SDK（builder 化）
  - `SimpleApiKey` 等 model 包 API 变更核对
- 适配 Spring Boot 4.0 / Spring Framework 7 基线变更
- 保持对外 API 签名不变（`cn.lightr.ai.*` 各模块），不破坏使用方
- 保持 MCP client/server 既有能力：工具发现、同步/异步工具调用、tools 变更事件、注解扫描（@McpTool/@McpPrompt/@McpResource 等）

## Constraints

- Java 版本保持 **17**（Spring Boot 4 / Framework 7 基线仍为 17）
- Maven 多模块结构（core / dependencies / mcp / chat-memory / agent）不变
- 私有仓库发布流程（jwzh）不变
- 不引入 ChatClient（维持 ChatModel 直连架构）
- 本次仅做升级适配，不新增业务功能

## Acceptance Criteria

- [ ] 全部模块 `mvn clean install` 通过（测试可跳过，但测试源码须编译通过）
- [ ] zhipuai 相关依赖/import/分支全部移除，`grep -ri zhipu` 无残留
- [ ] OpenAI：普通 chat、流式 chat、工具调用（internalToolExecutionEnabled 行为）冒烟通过
- [ ] Anthropic：普通 chat、流式 chat、工具调用冒烟通过
- [ ] MCP client：可发现并调用一个真实 MCP server 的工具（sync + async）
- [ ] MCP server：@McpTool 注解扫描、工具注册正常
- [ ] chat-memory：多轮会话记忆 + 历史限流验证通过
- [ ] agent：ReAct/Dyna 工具调用流程（含 `internalToolExecutionEnabled(false)` 手动执行分支）行为一致
- [ ] 对外 API 签名（cn.lightr.ai.* 公共接口/类）与升级前一致
- [ ] 工程版本升为 2.0.0，CHANGELOG / README 更新
- [ ] 发布到私有仓库 jwzh 成功

## Notes

- 规划期间版本已核实（Maven Central）：spring-ai-bom 2.0.0、spring-boot-dependencies 4.0.7（4.0.x 最新补丁）、zhipuai 止于 2.0.0-M4
- 执行细节见 `design.md`（技术方案）与 `implement.md`（分阶段计划）
