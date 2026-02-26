/*
 * Copyright 2025-2025 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package cn.lightr.ai.mcp.client.common.service;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import io.modelcontextprotocol.client.McpAsyncClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.spec.McpSchema;

import cn.lightr.ai.mcp.client.common.autoconfigure.properties.McpClientCommonProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * MCP 服务器信息服务
 * <p>
 * 提供获取当前连接的 MCP 服务器信息、数量、工具数等功能
 *
 * @author Yangki Zhang
 * @since 1.0.0
 */
public class McpServerInfoService {

	private static final Logger logger = LoggerFactory.getLogger(McpServerInfoService.class);

	private final McpClientCommonProperties.ClientType clientType;

	private final List<McpSyncClient> syncClients;

	private final List<McpAsyncClient> asyncClients;

	private final McpServerManager serverManager;

	private final Map<String, McpServerInfo> serverInfoCache = new ConcurrentHashMap<>();

	public McpServerInfoService(McpClientCommonProperties.ClientType clientType,
			List<McpSyncClient> syncClients,
			List<McpAsyncClient> asyncClients,
			McpServerManager serverManager) {
		this.clientType = clientType;
		this.syncClients = syncClients != null ? syncClients : Collections.emptyList();
		this.asyncClients = asyncClients != null ? asyncClients : Collections.emptyList();
		this.serverManager = serverManager;
	}

	/**
	 * 获取所有 MCP 服务器信息
	 * @return MCP 服务器信息列表
	 */
	public List<McpServerInfo> getAllServerInfo() {
		if (clientType == McpClientCommonProperties.ClientType.SYNC) {
			return syncClients.stream()
					.map(this::buildSyncServerInfo)
					.collect(Collectors.toList());
		} else {
			return asyncClients.stream()
					.map(this::buildAsyncServerInfo)
					.collect(Collectors.toList());
		}
	}

	/**
	 * 根据服务器名称获取服务器信息
	 * @param serverName 服务器名称
	 * @return MCP 服务器信息，如果不存在则返回 null
	 */
	public McpServerInfo getServerInfo(String serverName) {
		if (clientType == McpClientCommonProperties.ClientType.SYNC) {
			return syncClients.stream()
					.filter(client -> extractServerName(client).equals(serverName))
					.findFirst()
					.map(this::buildSyncServerInfo)
					.orElse(null);
		} else {
			return asyncClients.stream()
					.filter(client -> extractServerName(client).equals(serverName))
					.findFirst()
					.map(this::buildAsyncServerInfo)
					.orElse(null);
		}
	}

	/**
	 * 获取连接的服务器总数
	 * @return 服务器数量
	 */
	public int getServerCount() {
		return clientType == McpClientCommonProperties.ClientType.SYNC
				? syncClients.size()
				: asyncClients.size();
	}

	/**
	 * 获取所有服务器的工具总数
	 * @return 工具总数
	 */
	public int getTotalToolCount() {
		return getAllServerInfo().stream()
				.mapToInt(McpServerInfo::toolCount)
				.sum();
	}

	/**
	 * 获取所有服务器的资源总数
	 * @return 资源总数
	 */
	public int getTotalResourceCount() {
		return getAllServerInfo().stream()
				.mapToInt(McpServerInfo::resourceCount)
				.sum();
	}

	/**
	 * 获取所有服务器的提示词总数
	 * @return 提示词总数
	 */
	public int getTotalPromptCount() {
		return getAllServerInfo().stream()
				.mapToInt(McpServerInfo::promptCount)
				.sum();
	}

	/**
	 * 获取所有可用的工具名称
	 * @return 工具名称列表
	 */
	public List<String> getAllToolNames() {
		return getAllServerInfo().stream()
				.flatMap(info -> info.tools().stream())
				.distinct()
				.collect(Collectors.toList());
	}

	/**
	 * 检查服务器是否已连接
	 * @param serverName 服务器名称
	 * @return 是否已连接
	 */
	public boolean isServerConnected(String serverName) {
		McpServerInfo info = getServerInfo(serverName);
		return info != null && info.connected();
	}

	private McpServerInfo buildSyncServerInfo(McpSyncClient client) {
		try {
			String serverName = extractServerName(client);
			boolean initialized = client.isInitialized();
			boolean connected = initialized;

			List<McpSchema.Tool> tools = Collections.emptyList();
			List<McpSchema.Resource> resources = Collections.emptyList();
			List<McpSchema.Prompt> prompts = Collections.emptyList();

			if (initialized) {
				try {
					McpSchema.ListToolsResult toolsResult = client.listTools();
					tools = toolsResult != null && toolsResult.tools() != null ? toolsResult.tools() : Collections.emptyList();
				} catch (Exception e) {
					logger.warn("Failed to list tools for server: {}", serverName, e);
				}

				try {
					McpSchema.ListResourcesResult resourcesResult = client.listResources();
					resources = resourcesResult != null && resourcesResult.resources() != null ? resourcesResult.resources() : Collections.emptyList();
				} catch (Exception e) {
					logger.warn("Failed to list resources for server: {}", serverName, e);
				}

				try {
					McpSchema.ListPromptsResult promptsResult = client.listPrompts();
					prompts = promptsResult != null && promptsResult.prompts() != null ? promptsResult.prompts() : Collections.emptyList();
				} catch (Exception e) {
					logger.warn("Failed to list prompts for server: {}", serverName, e);
				}
			}

			List<String> toolNames = tools.stream()
					.map(McpSchema.Tool::name)
					.collect(Collectors.toList());

			McpSchema.Implementation serverImpl = null;
			try {
				serverImpl = client.getServerInfo();
			} catch (Exception e) {
				logger.warn("Failed to get server info for: {}", serverName, e);
			}

			McpServerInfo.ServerImplementation serverInfo = serverImpl != null
					? new McpServerInfo.ServerImplementation(serverImpl.name(), serverImpl.version())
					: new McpServerInfo.ServerImplementation("Unknown", "Unknown");

			// 获取服务器类型和能力
			McpServerInfo.ServerType serverType = serverManager != null 
					? serverManager.getServerType(serverName) 
					: McpServerInfo.ServerType.INITIALIZED;
			boolean isRunning = serverManager != null && serverManager.isServerRunning(serverName);
			
			McpServerInfo.ServerCapabilities capabilities = serverType == McpServerInfo.ServerType.DYNAMIC
					? McpServerInfo.ServerCapabilities.forDynamicServer(isRunning)
					: McpServerInfo.ServerCapabilities.forInitializedServer(isRunning);

			return new McpServerInfo(
					serverName,
					serverType,
					connected,
					initialized,
					tools.size(),
					resources.size(),
					prompts.size(),
					toolNames,
					serverInfo,
					capabilities
			);
		} catch (Exception e) {
			logger.error("Failed to build server info for sync client", e);
			return buildErrorServerInfo(extractServerName(client));
		}
	}

	private McpServerInfo buildAsyncServerInfo(McpAsyncClient client) {
		try {
			String serverName = extractServerName(client);
			boolean initialized = client.isInitialized();
			boolean connected = initialized;

			List<McpSchema.Tool> tools = Collections.emptyList();
			List<McpSchema.Resource> resources = Collections.emptyList();
			List<McpSchema.Prompt> prompts = Collections.emptyList();

			if (initialized) {
				try {
					McpSchema.ListToolsResult toolsResult = client.listTools().block();
					tools = toolsResult != null && toolsResult.tools() != null ? toolsResult.tools() : Collections.emptyList();
				} catch (Exception e) {
					logger.warn("Failed to list tools for server: {}", serverName, e);
				}

				try {
					McpSchema.ListResourcesResult resourcesResult = client.listResources().block();
					resources = resourcesResult != null && resourcesResult.resources() != null ? resourcesResult.resources() : Collections.emptyList();
				} catch (Exception e) {
					logger.warn("Failed to list resources for server: {}", serverName, e);
				}

				try {
					McpSchema.ListPromptsResult promptsResult = client.listPrompts().block();
					prompts = promptsResult != null && promptsResult.prompts() != null ? promptsResult.prompts() : Collections.emptyList();
				} catch (Exception e) {
					logger.warn("Failed to list prompts for server: {}", serverName, e);
				}
			}

			List<String> toolNames = tools.stream()
					.map(McpSchema.Tool::name)
					.collect(Collectors.toList());

			McpSchema.Implementation serverImpl = null;
			try {
				serverImpl = client.getServerInfo();
			} catch (Exception e) {
				logger.warn("Failed to get server info for: {}", serverName, e);
			}

			McpServerInfo.ServerImplementation serverInfo = serverImpl != null
					? new McpServerInfo.ServerImplementation(serverImpl.name(), serverImpl.version())
					: new McpServerInfo.ServerImplementation("Unknown", "Unknown");

			// 获取服务器类型和能力
			McpServerInfo.ServerType serverType = serverManager != null 
					? serverManager.getServerType(serverName) 
					: McpServerInfo.ServerType.INITIALIZED;
			boolean isRunning = serverManager != null && serverManager.isServerRunning(serverName);
			
			McpServerInfo.ServerCapabilities capabilities = serverType == McpServerInfo.ServerType.DYNAMIC
					? McpServerInfo.ServerCapabilities.forDynamicServer(isRunning)
					: McpServerInfo.ServerCapabilities.forInitializedServer(isRunning);

			return new McpServerInfo(
					serverName,
					serverType,
					connected,
					initialized,
					tools.size(),
					resources.size(),
					prompts.size(),
					toolNames,
					serverInfo,
					capabilities
			);
		} catch (Exception e) {
			logger.error("Failed to build server info for async client", e);
			return buildErrorServerInfo(extractServerName(client));
		}
	}

	private McpServerInfo buildErrorServerInfo(String serverName) {
		return new McpServerInfo(
				serverName,
				McpServerInfo.ServerType.INITIALIZED,
				false,
				false,
				0,
				0,
				0,
				Collections.emptyList(),
				new McpServerInfo.ServerImplementation("Error", "Error"),
				new McpServerInfo.ServerCapabilities(false, false, false, false)
		);
	}

	private String extractServerName(McpSyncClient client) {
		try {
			McpSchema.Implementation clientInfo = client.getClientInfo();
			if (clientInfo != null && clientInfo.name() != null) {
				// 从 "mcp-client - serverName" 格式中提取 serverName
				String name = clientInfo.name();
				int dashIndex = name.lastIndexOf(" - ");
				return dashIndex > 0 ? name.substring(dashIndex + 3) : name;
			}
		} catch (Exception e) {
			logger.warn("Failed to extract server name from sync client", e);
		}
		return "Unknown";
	}

	private String extractServerName(McpAsyncClient client) {
		try {
			McpSchema.Implementation clientInfo = client.getClientInfo();
			if (clientInfo != null && clientInfo.name() != null) {
				// 从 "mcp-client - serverName" 格式中提取 serverName
				String name = clientInfo.name();
				int dashIndex = name.lastIndexOf(" - ");
				return dashIndex > 0 ? name.substring(dashIndex + 3) : name;
			}
		} catch (Exception e) {
			logger.warn("Failed to extract server name from async client", e);
		}
		return "Unknown";
	}
}
