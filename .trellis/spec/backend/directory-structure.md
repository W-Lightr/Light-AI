# Directory Structure

> How backend code is organized in this project.

---

## Overview

This is a **Java 17 + Spring Boot** multi-module Maven project for AI integration (Light-AI). The project follows a modular architecture where each module has a specific responsibility.

---

## Directory Layout

```
light-ai/
├── light-ai-core/           # Core AI engine and client
│   └── src/main/java/cn/lightr/ai/core/
│       ├── autoconfigure/   # Spring Boot auto-configuration
│       ├── client/          # Main client API (LightAIClient)
│       ├── config/          # Configuration classes
│       ├── engine/          # AI engine abstraction (Spring AI, Custom)
│       ├── logger/          # Request logging
│       ├── message/         # Message models (ChatMessage, Conversation)
│       ├── middleware/      # Middleware pattern for request processing
│       ├── provider/        # Provider management (OpenAI, Anthropic, etc.)
│       └── constants/       # Constants and enums
│
├── light-ai-agent/          # AI Agent framework
│   └── src/main/java/cn/lightr/ai/agent/
│       ├── builder/         # Agent builder factory
│       ├── config/          # Agent auto-configuration
│       ├── core/            # Core agent classes (Agent, BaseAgent, ReActAgent)
│       ├── model/           # Agent models (streaming results)
│       ├── recorder/        # Execution recording
│       ├── service/         # Agent services (parallel execution, streaming)
│       ├── session/         # Session memory management
│       └── tool/            # Tool definitions and execution
│
├── light-ai-mcp/            # MCP (Model Context Protocol) support
│   ├── light-ai-mcp-client/ # MCP client implementation
│   └── light-ai-mcp-server/ # MCP server implementation
│
├── light-ai-chat-memory/    # Chat memory management
│
├── light-ai-dependencies/   # BOM for dependency management
│
└── docs/                    # Documentation
```

---

## Module Organization

### Core Module (`light-ai-core`)
- **Purpose**: Core AI client and engine abstraction
- **Key Classes**: `LightAIClient`, `AIEngine`, `ProviderRegistry`
- **Pattern**: Strategy pattern for different AI engines

### Agent Module (`light-ai-agent`)
- **Purpose**: ReAct Agent framework with tool support
- **Key Classes**: `Agent`, `BaseAgent`, `ReActAgent`, `DynamicAgent`
- **Pattern**: Template Method pattern for agent execution

### MCP Module (`light-ai-mcp`)
- **Purpose**: Model Context Protocol client/server support
- **Structure**: Split into client and server sub-modules

---

## Naming Conventions

| Type | Convention | Example |
|------|------------|---------|
| Package | lowercase | `cn.lightr.ai.core.engine` |
| Class | PascalCase | `LightAIClient`, `AIEngine` |
| Interface | noun or adjective | `Agent`, `AIEngine`, `ProviderConfigSource` |
| Abstract class | `Base` prefix | `BaseAgent` |
| Configuration | `*AutoConfiguration` | `LightAiAutoConfiguration` |
| Properties | `*Properties` | `AgentProperties`, `LightAiProperties` |
| Service | `*Service` | `ParallelExecutionService` |
| Record | `*Record` | `AgentExecutionRecord` |
| Result | `*Result` | `AgentExecResult`, `ToolExecuteResult` |
| Constants | UPPER_SNAKE_CASE | `MAX_STEPS`, `DEFAULT_TIMEOUT` |

---

## Examples

### Well-organized modules:
- `light-ai-core/src/main/java/cn/lightr/ai/core/engine/` - Clean engine abstraction
- `light-ai-agent/src/main/java/cn/lightr/ai/agent/core/` - Agent interface hierarchy

### New feature placement:
| Feature Type | Location |
|--------------|----------|
| New AI engine | `light-ai-core/engine/` |
| New agent type | `light-ai-agent/core/` |
| New tool | `light-ai-agent/tool/` |
| MCP integration | `light-ai-mcp/` |
