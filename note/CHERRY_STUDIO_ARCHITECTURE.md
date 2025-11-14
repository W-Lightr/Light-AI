
# Cherry Studio 项目架构文档

> 版本: 1.7.0-beta.3
> 生成时间: 2025-11-12
> 文档类型: 技术架构说明

---

## 📋 目录

1. [项目概述](#项目概述)
2. [整体架构](#整体架构)
3. [核心模块详解](#核心模块详解)
4. [对话流程](#对话流程)
5. [MCP服务集成](#mcp服务集成)
6. [知识库实现](#知识库实现)
7. [图片生成功能](#图片生成功能)
8. [技术栈](#技术栈)
9. [架构图](#架构图)

---

## 项目概述

### 基本信息

Cherry Studio 是一款功能强大的 AI 桌面客户端应用，支持多种大语言模型（LLM）提供商，可在 Windows、Mac 和 Linux 平台运行。

**核心特性:**
- ☁️ 支持主流 LLM 云服务：OpenAI、Gemini、Anthropic 等
- 🔗 集成 AI 网络服务：Claude、Perplexity、Poe 等
- 💻 本地模型支持：Ollama、LM Studio
- 📚 300+ 预配置 AI 助手
- 🤖 自定义助手创建
- 💬 多模型同时对话
- 📄 支持文本、图片、Office、PDF 等多种文件格式
- ⚙️ MCP (Model Context Protocol) 服务器支持
- 🔍 全局搜索功能
- 📊 Mermaid 图表可视化

### 技术架构概览

Cherry Studio 采用 **Electron + React + TypeScript** 技术栈，是典型的桌面端跨平台应用架构：

```
┌─────────────────────────────────────────────────────────────┐
│                    Cherry Studio 应用                        │
├─────────────────────────────────────────────────────────────┤
│  Main Process (Node.js)         │  Renderer Process (Web)   │
│  ├─ Services                    │  ├─ UI Components         │
│  ├─ MCP Manager                 │  ├─ Store (Redux)         │
│  ├─ Knowledge Base              │  ├─ AI Core (New)         │
│  └─ IPC Handlers                │  └─ AI Core (Legacy)      │
├─────────────────────────────────────────────────────────────┤
│                 Packages (Monorepo)                          │
│  ├─ @cherrystudio/ai-core (新架构)                          │
│  ├─ @cherrystudio/embedjs (知识库)                          │
│  └─ @cherrystudio/extension-table-plus                      │
└─────────────────────────────────────────────────────────────┘
```

---

## 整体架构

### 架构层次

Cherry Studio 采用分层架构设计，各层职责清晰：

```mermaid
graph TB
    subgraph "用户界面层"
        UI[React UI Components]
        Pages[Pages & Views]
    end

    subgraph "应用逻辑层"
        Store[Redux Store]
        Hooks[Custom Hooks]
        Services[Services]
    end

    subgraph "AI核心层"
        NewAI[AI Core New<br/>Vercel AI SDK]
        LegacyAI[AI Core Legacy<br/>原有实现]
        Providers[Provider Clients]
    end

    subgraph "数据层"
        DB[(Dexie/IndexedDB)]
        Cache[Cache Service]
        KeyV[KeyV Storage]
    end

    subgraph "系统服务层"
        MCP[MCP Service]
        Knowledge[Knowledge Base]
        Memory[Memory Service]
    end

    UI --> Store
    Pages --> Hooks
    Hooks --> Services
    Store --> Services
    Services --> NewAI
    Services --> LegacyAI
    NewAI --> Providers
    LegacyAI --> Providers
    Services --> DB
    Services --> Cache
    Services --> MCP
    Services --> Knowledge
    Knowledge --> Memory
```

### 主要目录结构

```
cherry-studio/
├── src/
│   ├── main/                      # Electron 主进程
│   │   ├── services/              # 系统服务
│   │   │   ├── MCPService.ts      # MCP 服务管理
│   │   │   ├── agents/            # Agent 服务
│   │   │   └── mcp/               # MCP OAuth 等
│   │   ├── mcpServers/            # 内置 MCP 服务器
│   │   ├── knowledge/             # 知识库服务
│   │   └── integration/           # 第三方集成
│   │
│   ├── renderer/                  # Electron 渲染进程
│   │   └── src/
│   │       ├── aiCore/            # AI 核心层
│   │       │   ├── index_new.ts   # 新架构入口
│   │       │   ├── legacy/        # 旧架构实现
│   │       │   ├── middleware/    # 中间件系统
│   │       │   └── provider/      # Provider 配置
│   │       ├── store/             # Redux 状态管理
│   │       ├── services/          # 业务服务
│   │       ├── components/        # UI 组件
│   │       └── pages/             # 页面组件
│   │
│   └── preload/                   # Electron Preload 脚本
│
├── packages/                      # Monorepo 包
│   ├── aiCore/                    # @cherrystudio/ai-core
│   │   └── src/core/
│   │       ├── models/            # 模型层
│   │       ├── runtime/           # 运行时层
│   │       ├── middleware/        # 中间件
│   │       ├── plugins/           # 插件系统
│   │       └── providers/         # Provider 管理
│   │
│   ├── embedjs/                   # 知识库核心
│   └── mcp-trace/                 # MCP 追踪
│
└── resources/                     # 资源文件
    ├── database/                  # 数据库脚本
    └── cherry-studio/             # 静态资源
```

---

## 核心模块详解

### 1. AI Core 架构（双架构并存）

Cherry Studio 的 AI 核心层目前处于**新旧架构并存**的状态，正在从 Legacy 架构迁移到基于 Vercel AI SDK 的新架构。

#### 1.1 新架构 (@cherrystudio/ai-core)

**设计理念:**
- 基于 Vercel AI SDK 构建统一接口
- 函数式优先，避免过度抽象
- 插件化架构，支持扩展
- 为 OpenAI Agents SDK 集成预留空间

**核心层次:**

```typescript
// packages/aiCore/src/core/

models/              // 模型层 - 统一模型创建
  ├── factory.ts           // createModel() 工厂函数
  ├── ModelCreator.ts      // 模型创建器
  └── types.ts             // 类型定义

runtime/             // 运行时层 - 执行和API
  ├── executor.ts          // RuntimeExecutor 类
  ├── pluginEngine.ts      // 插件引擎
  └── types.ts

plugins/             // 插件系统
  ├── types.ts             // 插件接口定义
  ├── manager.ts           // 插件管理器
  └── built-in/            // 内置插件
      ├── logging.ts       // 日志插件
      ├── webSearchPlugin/ // 网络搜索
      └── toolUsePlugin/   // 工具调用

providers/           // Provider 管理
  ├── registry.ts          // 19+ Provider 注册表
  ├── factory.ts           // Provider 工厂
  └── types.ts

middleware/          // 中间件系统
  └── wrapper.ts           // AI SDK 原生中间件包装
```

**使用方式示例:**

```typescript
// 方式1: 函数式调用（简单场景）
import { streamText } from '@cherrystudio/ai-core/runtime'

const stream = await streamText(
  'anthropic',
  { apiKey: 'your-api-key' },
  'claude-3',
  { messages: [{ role: 'user', content: 'Hello!' }] },
  [loggingPlugin]
)

// 方式2: 执行器实例（复杂场景）
import { createExecutor } from '@cherrystudio/ai-core/runtime'

const executor = createExecutor('openai', { apiKey: 'key' }, [plugins])
await executor.streamText('gpt-4', { messages: [...] })

// 方式3: 静态工厂方法
import { RuntimeExecutor } from '@cherrystudio/ai-core/runtime'

const executor = RuntimeExecutor.create('anthropic', { apiKey: 'key' })
```

**插件系统架构:**

```typescript
export interface AiPlugin {
  name: string
  enforce?: 'pre' | 'post'

  // First 钩子 - 只执行第一个返回值
  resolveModel?: (modelId: string, context) => string | null

  // Sequential 钩子 - 链式执行
  transformParams?: (params, context) => any
  transformResult?: (result, context) => any

  // Parallel 钩子 - 并行执行
  onRequestStart?: (context) => void
  onRequestEnd?: (context, result) => void
  onError?: (error, context) => void

  // Stream 处理
  transformStream?: () => TransformStream
}
```

#### 1.2 Legacy 架构

**核心文件:**
- `src/renderer/src/aiCore/legacy/index.ts` - 主入口
- `src/renderer/src/aiCore/legacy/clients/` - Provider 客户端实现
- `src/renderer/src/aiCore/legacy/middleware/` - 中间件系统

**Provider 客户端层次:**

```typescript
// 抽象基类
BaseApiClient<TSdkInstance, TSdkParams, TRawOutput, ...>
  │
  ├─ OpenAIBaseClient          // OpenAI 兼容基类
  │   ├─ OpenAIApiClient       // 标准 OpenAI
  │   ├─ OpenAIResponseAPIClient // OpenAI Responses API
  │   └─ CherryAiAPIClient     // CherryAI
  │
  ├─ GeminiAPIClient           // Google Gemini
  ├─ AnthropicAPIClient        // Anthropic Claude
  └─ AwsBedrockAPIClient       // AWS Bedrock
```

**核心方法:**

```typescript
class BaseApiClient {
  // 核心 API 端点
  abstract createCompletions(payload, options): Promise<RawOutput>
  abstract generateImage(params): Promise<string[]>

  // 中间件相关
  abstract getRequestTransformer(): RequestTransformer
  abstract getResponseChunkTransformer(ctx): ResponseChunkTransformer

  // 工具转换
  abstract convertMcpToolsToSdkTools(tools): SdkTool[]
  abstract convertSdkToolCallToMcp(toolCall, tools): MCPTool

  // 消息处理
  abstract buildSdkMessages(...): MessageParam[]
  abstract estimateMessageTokens(message): number
}
```

#### 1.3 架构迁移状态

目前项目中两套架构并存：

```typescript
// src/renderer/src/aiCore/index_new.ts
export class ModernAiProvider {
  private legacyProvider: LegacyAiProvider
  private model?: Model

  async completions(modelId, params, providerConfig) {
    // 如果支持图片生成，回退到 legacy
    if (SUPPORTED_IMAGE_ENDPOINT_LIST.includes(endpoint)) {
      return await this.legacyProvider.completions(legacyParams)
    }

    // 使用新架构的 AI SDK
    if (useTrace) {
      return await this._completionsForTrace(model, params, config)
    } else {
      return await this._completionsOrImageGeneration(model, params, config)
    }
  }
}
```

### 2. Redux Store 状态管理

Cherry Studio 使用 Redux Toolkit 进行状态管理，主要包含以下切片：

```typescript
// src/renderer/src/store/

store/
├── index.ts              // Store 配置和导出
├── settings.ts           // 应用设置
├── runtime.ts            // 运行时状态
├── assistants.ts         // 助手管理
├── messages.ts           // 消息管理
├── topics.ts             // 对话主题
└── thunk/
    ├── messageThunk.ts   // 消息相关 thunk
    └── messageThunk.v2.ts // 新版本实现
```

**核心 State 结构:**

```typescript
interface RuntimeState {
  avatar: string
  generating: boolean        // 是否正在生成
  translating: boolean       // 是否正在翻译
  minappShow: boolean        // 小程序显示状态
  chat: {
    activeTopic: Topic | null
    activeAgentId: string | null
    isMultiSelectMode: boolean
    selectedMessageIds: string[]
  }
  websearch: {
    activeSearches: Record<string, WebSearchStatus>
  }
}

interface SettingsState {
  theme: string
  language: LanguageVarious
  sendMessageShortcut: SendMessageShortcut
  openAI: OpenAISettings
  // ... 更多设置
}
```

### 3. 消息和对话管理

#### 3.1 消息数据结构

```typescript
interface Message {
  id: string
  role: 'user' | 'assistant' | 'system'
  topicId: string
  assistantId?: string
  modelId?: string

  // 块结构 - 支持多种内容类型
  blocks: MessageBlock[]

  // 元数据
  createdAt: number
  updatedAt: number
  traceId?: string        // 追踪ID
  parentId?: string       // 父消息ID（用于重新生成）
}

interface MessageBlock {
  id: string
  type: 'text' | 'image' | 'file' | 'tool_call' | 'tool_result'
  content: string | ImageContent | FileContent | ToolCallContent
}
```

#### 3.2 数据持久化

Cherry Studio 使用 Dexie.js (IndexedDB 封装) 进行客户端数据持久化：

```typescript
// 主要表结构
class CherryStudioDatabase extends Dexie {
  topics!: Table<Topic>
  messages!: Table<Message>
  assistants!: Table<Assistant>
  settings!: Table<Setting>
  files!: Table<FileInfo>
  knowledgeBases!: Table<KnowledgeBase>
}
```

### 4. IPC 通信机制

Main Process 和 Renderer Process 之间通过 Electron IPC 通信：

```typescript
// src/shared/IpcChannel.ts - 定义所有 IPC 频道
export enum IpcChannel {
  // MCP 相关
  Mcp_ListTools = 'mcp:list-tools',
  Mcp_CallTool = 'mcp:call-tool',
  Mcp_Progress = 'mcp:progress',

  // 知识库相关
  Knowledge_Search = 'knowledge:search',
  Knowledge_Add = 'knowledge:add',

  // 文件操作
  File_Read = 'file:read',
  File_Write = 'file:write',

  // ... 更多频道
}

// Preload 脚本暴露安全的 API
contextBridge.exposeInMainWorld('api', {
  mcp: {
    listTools: (server) => ipcRenderer.invoke(IpcChannel.Mcp_ListTools, server),
    callTool: (params) => ipcRenderer.invoke(IpcChannel.Mcp_CallTool, params)
  },
  knowledge: {
    search: (query) => ipcRenderer.invoke(IpcChannel.Knowledge_Search, query)
  }
})
```

---

## 对话流程

### 完整对话流程图

```mermaid
sequenceDiagram
    participant User as 用户
    participant UI as React UI
    participant Store as Redux Store
    participant Service as ApiService
    participant AICore as AI Core
    participant Provider as Provider Client
    participant MCP as MCP Service
    participant LLM as LLM API

    User->>UI: 输入消息并发送
    UI->>Store: dispatch(sendMessage)

    Store->>Store: 创建用户消息
    Store->>Store: 保存到 IndexedDB

    Store->>Service: 调用 sendMessageStream

    Service->>Service: 准备参数<br/>(messages, tools, config)

    alt 需要知识库搜索
        Service->>Service: 执行知识库查询
        Service->>Service: 添加引用到消息
    end

    alt 需要网络搜索
        Service->>Service: 执行网络搜索
        Service->>Service: 添加搜索结果
    end

    alt 有 MCP 工具
        Service->>MCP: listTools(server)
        MCP-->>Service: 返回工具列表
        Service->>Service: 转换为 SDK 工具格式
    end

    Service->>AICore: completions(model, params)

    AICore->>AICore: 选择 Legacy/New 实现
    AICore->>Provider: createCompletions(payload)
    Provider->>LLM: HTTP Request

    LLM-->>Provider: Stream Response
    Provider-->>AICore: 转换为统一格式
    AICore-->>Service: Stream Chunks

    loop 处理每个 Chunk
        Service->>UI: 更新消息内容
        UI->>User: 实时显示

        alt Chunk 包含工具调用
            Service->>Service: 收集工具调用
        end
    end

    alt 有工具调用需要执行
        Service->>MCP: callTool(server, name, args)
        MCP->>MCP: 执行工具
        MCP-->>Service: 工具结果

        Service->>Service: 构建工具结果消息
        Service->>AICore: 再次调用 completions<br/>(带工具结果)

        AICore->>Provider: createCompletions
        Provider->>LLM: HTTP Request
        LLM-->>Provider: Stream Response
        Provider-->>AICore: Chunks
        AICore-->>Service: Chunks

        loop 处理工具后的响应
            Service->>UI: 更新消息
            UI->>User: 显示最终结果
        end
    end

    Service->>Store: 保存完整的助手消息
    Store->>Store: 更新 IndexedDB
```

### 关键代码路径

#### 1. 发送消息入口

```typescript
// src/renderer/src/store/thunk/messageThunk.ts

export const sendMessage = (
  topicId: string,
  userMessage: Message,
  assistant: Assistant,
  config: SendMessageConfig
) => async (dispatch: AppDispatch) => {
  try {
    // 1. 保存用户消息
    await MessageService.addMessage(userMessage)
    dispatch(addMessage(userMessage))

    // 2. 准备配置
    const models = getModelsForAssistant(assistant)

    // 3. 为每个模型创建助手消息
    for (const model of models) {
      const assistantMessage = createEmptyAssistantMessage(
        topicId,
        assistant.id,
        model.id
      )

      await MessageService.addMessage(assistantMessage)
      dispatch(addMessage(assistantMessage))

      // 4. 开始流式生成
      await ApiService.sendMessageStream({
        model,
        userMessage,
        assistantMessage,
        topic,
        assistant,
        mcpTools,
        ...config
      })
    }
  } catch (error) {
    logger.error('Error in sendMessage:', error)
  }
}
```

#### 2. 流式响应处理

```typescript
// src/renderer/src/services/ApiService.ts

export async function sendMessageStream(params: SendMessageStreamParams) {
  const {
    model,
    userMessage,
    assistantMessage,
    assistant,
    mcpTools,
    onChunk,
    onFinish
  } = params

  // 准备 AI SDK 参数
  const aiSdkParams = {
    messages: buildMessages(userMessage, previousMessages),
    tools: mcpTools ? convertToSdkTools(mcpTools) : undefined,
    temperature: assistant.settings?.temperature,
    maxTokens: assistant.settings?.maxTokens
  }

  // 中间件配置
  const middlewareConfig = {
    enableToolUse: !!mcpTools,
    enableWebSearch: assistant.settings?.enableWebSearch,
    enableKnowledge: assistant.settings?.enableKnowledge
  }

  // 调用 AI Core
  const { getText, stream } = await AI.completions(
    model.id,
    aiSdkParams,
    middlewareConfig
  )

  // 处理流
  for await (const chunk of stream) {
    if (chunk.type === 'text-delta') {
      // 更新消息文本
      await updateMessageBlock(assistantMessage.id, chunk.textDelta)
      onChunk?.(chunk)
    } else if (chunk.type === 'tool-call') {
      // 处理工具调用
      const toolCalls = collectToolCalls(chunk)

      // 执行工具
      const toolResults = await executeTools(toolCalls, mcpTools)

      // 递归调用继续对话
      await continueWithToolResults(toolResults)
    }
  }

  // 完成
  const finalText = await getText()
  onFinish?.(finalText)
}
```

#### 3. 工具调用流程

```typescript
// MCP 工具调用
async function executeTools(toolCalls, mcpTools) {
  const results = []

  for (const toolCall of toolCalls) {
    // 找到对应的 MCP 工具
    const mcpTool = findMcpTool(toolCall.name, mcpTools)

    // 调用 Main Process 的 MCP Service
    const result = await window.api.mcp.callTool({
      server: mcpTool.server,
      name: mcpTool.name,
      args: toolCall.arguments,
      callId: toolCall.id
    })

    results.push({
      toolCallId: toolCall.id,
      result: result.content
    })
  }

  return results
}
```

---

## MCP服务集成

### MCP 架构概述

Model Context Protocol (MCP) 是一个开放协议,用于将 AI 应用程序与外部数据源和工具连接。Cherry Studio 实现了完整的 MCP 客户端和服务器支持。

```mermaid
graph LR
    subgraph "Cherry Studio"
        UI[用户界面]
        MCPService[MCP Service<br/>Main Process]
        MCPClient[MCP Client]
    end

    subgraph "内置 MCP 服务器"
        Memory[Memory Server]
        FileSystem[FileSystem Server]
        Fetch[Fetch Server]
        BraveSearch[Brave Search Server]
        Python[Python Server]
    end

    subgraph "外部 MCP 服务器"
        NPX[NPX 服务器]
        HTTP[HTTP 服务器]
        Custom[自定义服务器]
    end

    UI --> MCPService
    MCPService --> MCPClient
    MCPClient --> Memory
    MCPClient --> FileSystem
    MCPClient --> Fetch
    MCPClient --> BraveSearch
    MCPClient --> Python
    MCPClient --> NPX
    MCPClient --> HTTP
    MCPClient --> Custom
```

### MCP Service 实现

```typescript
// src/main/services/MCPService.ts

class McpService {
  private clients: Map<string, Client> = new Map()
  private pendingClients: Map<string, Promise<Client>> = new Map()

  async initClient(server: MCPServer): Promise<Client> {
    const serverKey = this.getServerKey(server)

    // 检查缓存
    if (this.clients.has(serverKey)) {
      return this.clients.get(serverKey)!
    }

    // 创建客户端
    const client = new Client(
      { name: 'Cherry Studio', version: app.getVersion() },
      { capabilities: {} }
    )

    // 根据服务器类型创建传输层
    let transport

    if (isBuiltinMCPServer(server)) {
      // 内置服务器 - 内存传输
      const [clientTransport, serverTransport] =
        InMemoryTransport.createLinkedPair()

      const inMemoryServer = createInMemoryMCPServer(
        server.name,
        server.args,
        server.env
      )
      await inMemoryServer.connect(serverTransport)
      transport = clientTransport

    } else if (server.baseUrl) {
      // HTTP/SSE 服务器
      if (server.type === 'streamableHttp') {
        transport = new StreamableHTTPClientTransport(
          new URL(server.baseUrl),
          { /* options */ }
        )
      } else {
        transport = new SSEClientTransport(
          new URL(server.baseUrl),
          { /* options */ }
        )
      }

    } else if (server.command) {
      // Stdio 服务器 (npx, uvx 等)
      let cmd = server.command
      let args = [...(server.args || [])]

      // 特殊处理 npx/uvx 命令
      if (cmd === 'npx') {
        cmd = await getBinaryPath('bun')  // 使用 bun 替代 npx
        args.unshift('-y', 'x')
      }

      transport = new StdioClientTransport({
        command: cmd,
        args,
        env: { ...loginShellEnv, ...server.env }
      })
    }

    // 连接
    await client.connect(transport)

    // 设置通知处理器
    this.setupNotificationHandlers(client, server)

    // 缓存客户端
    this.clients.set(serverKey, client)

    return client
  }

  async listTools(server: MCPServer): Promise<MCPTool[]> {
    const client = await this.initClient(server)
    const { tools } = await client.listTools()

    return tools.map(tool => ({
      ...tool,
      id: buildFunctionCallToolName(server.name, tool.name),
      serverId: server.id,
      serverName: server.name,
      type: 'mcp'
    }))
  }

  async callTool(params: CallToolArgs): Promise<MCPCallToolResponse> {
    const { server, name, args, callId } = params
    const client = await this.initClient(server)

    const abortController = new AbortController()
    this.activeToolCalls.set(callId, abortController)

    try {
      const result = await client.callTool(
        { name, arguments: args },
        undefined,
        {
          onprogress: (progress) => {
            // 向渲染进程发送进度事件
            mainWindow.webContents.send(IpcChannel.Mcp_Progress, {
              callId,
              progress: progress.progress / (progress.total || 1)
            })
          },
          timeout: server.timeout * 1000,
          signal: abortController.signal
        }
      )

      return result
    } finally {
      this.activeToolCalls.delete(callId)
    }
  }

  // Prompts 和 Resources 支持
  async listPrompts(server: MCPServer): Promise<MCPPrompt[]>
  async getPrompt(server, name, args): Promise<GetPromptResult>
  async listResources(server: MCPServer): Promise<MCPResource[]>
  async getResource(server, uri): Promise<GetResourceResponse>
}
```

### 内置 MCP 服务器

Cherry Studio 包含多个内置 MCP 服务器：

```typescript
// src/main/mcpServers/factory.ts

export function createInMemoryMCPServer(
  name: BuiltinMCPServerName,
  args: string[],
  envs: Record<string, string>
): Server {
  switch (name) {
    case 'memory':
      return new MemoryServer(envs.MEMORY_FILE_PATH).server

    case 'sequential-thinking':
      return new ThinkingServer().server

    case 'brave-search':
      return new BraveSearchServer(envs.BRAVE_API_KEY).server

    case 'fetch':
      return new FetchServer().server

    case 'filesystem':
      return new FileSystemServer(args).server

    case 'dify-knowledge':
      return new DifyKnowledgeServer(envs.DIFY_KEY, args).server

    case 'python':
      return new PythonServer().server
  }
}
```

### MCP 工具在对话中的使用

```typescript


// 对话中使用 MCP 工具的完整流程

// 1. 获取可用工具
const mcpTools = await Promise.all(
  enabledServers.map(server =>
    window.api.mcp.listTools(server)
  )
).then(results => results.flat())

// 2. 转换为 SDK 工具格式
const sdkTools = client.convertMcpToolsToSdkTools(mcpTools)

// 3. 发送请求（包含工具定义）
const { stream } = await AI.completions(model.id, {
  messages: [...],
  tools: sdkTools
})

// 4. 处理工具调用响应
for await (const chunk of stream) {
  if (chunk.type === 'tool-call') {
    // 执行工具
    const result = await window.api.mcp.callTool({
      server: findServerForTool(chunk.toolName),
      name: chunk.toolName,
      args: chunk.toolArguments,
      callId: chunk.toolCallId
    })

    // 构建工具结果消息
    const toolResultMessage = buildToolResultMessage(result)

    // 继续对话
    await continueConversation(toolResultMessage)
  }
}
```

### MCP 缓存策略

```typescript
// MCP Service 使用分层缓存提高性能

class McpService {
  // 工具列表缓存 - 5分钟
  async listTools(server: MCPServer) {
    return withCache(
      this.listToolsImpl.bind(this),
      (server) => `mcp:list_tool:${this.getServerKey(server)}`,
      5 * 60 * 1000,  // TTL: 5 minutes
      `[MCP] Tools from ${server.name}`
    )(server)
  }

  // Prompts 缓存 - 60分钟
  async listPrompts(server: MCPServer) {
    return withCache(
      this.listPromptsImpl.bind(this),
      (server) => `mcp:list_prompts:${this.getServerKey(server)}`,
      60 * 60 * 1000,  // TTL: 60 minutes
      `[MCP] Prompts from ${server.name}`
    )(server)
  }
}
```

---

## 知识库实现

### 知识库架构

Cherry Studio 基于 @cherrystudio/embedjs 实现了完整的知识库系统，支持向量搜索、文档处理和多种数据源。

```mermaid
graph TB
    subgraph "用户界面"
        KnowledgeUI[知识库管理界面]
    end

    subgraph "渲染进程"
        KnowledgeService[Knowledge Service]
        SearchCache[搜索缓存]
    end

    subgraph "主进程 Knowledge Service"
        RAGApp[RAG Application]
        Loaders[文档加载器]
        VectorDB[向量数据库 LibSQL]
        Embeddings[Embedding 模型]
    end

    subgraph "文档处理"
        PDFLoader[PDF Loader]
        DocxLoader[DOCX Loader]
        MarkdownLoader[Markdown Loader]
    end

    KnowledgeUI --> KnowledgeService
    KnowledgeService --> RAGApp
    RAGApp --> Loaders
    RAGApp --> VectorDB
    RAGApp --> Embeddings
    Loaders --> PDFLoader
    Loaders --> DocxLoader
    Loaders --> MarkdownLoader
```

### 知识库在对话中的应用

知识库搜索结果会作为上下文引用注入到用户消息中，增强 AI 的回答能力。

---

## 图片生成功能

Cherry Studio 支持通过多个 Provider 生成图片，主要使用 OpenAI DALL-E、Stability AI 等服务。

```typescript
// 图片生成示例
async function generateImage(prompt: string, model: Model) {
  const AI = new AiProvider(model.provider)

  const imageUrls = await AI.generateImage({
    prompt,
    model: model.id,
    size: '1024x1024',
    quality: 'hd'
  })

  // 保存图片到消息
  for (const url of imageUrls) {
    await addImageToMessage(message.id, url)
  }
}
```

---

## 总结

Cherry Studio 是一个架构清晰、功能完善的 AI 桌面客户端应用。其核心特点包括：

1. **双架构并存**: 新旧 AI Core 架构共存，逐步迁移到基于 Vercel AI SDK 的现代化架构
2. **完整的 MCP 支持**: 实现了 MCP 客户端和多个内置服务器，支持工具调用
3. **强大的知识库系统**: 基于向量数据库的 RAG 实现，支持多种文档格式
4. **Electron 桌面应用**: 跨平台支持，Main/Renderer 进程分离，IPC 通信
5. **模块化设计**: Monorepo 结构，核心功能封装为独立包
6. **丰富的功能**: 支持多模型对话、文件处理、图片生成、网络搜索等

该架构为未来扩展（如 OpenAI Agents SDK 集成、插件市场等）预留了充足空间。

---

**文档生成时间**: 2025-11-12
**项目版本**: 1.7.0-beta.3
**文档作者**: AI Architect Assistant
