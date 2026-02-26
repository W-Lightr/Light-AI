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

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import cn.lightr.ai.mcp.client.common.autoconfigure.configurer.McpAsyncClientConfigurer;
import cn.lightr.ai.mcp.client.common.autoconfigure.configurer.McpSyncClientConfigurer;
import cn.lightr.ai.mcp.client.common.autoconfigure.properties.McpClientCommonProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.modelcontextprotocol.client.McpAsyncClient;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.ServerParameters;
import io.modelcontextprotocol.client.transport.StdioClientTransport;
import io.modelcontextprotocol.json.jackson.JacksonMcpJsonMapper;
import io.modelcontextprotocol.spec.McpClientTransport;
import io.modelcontextprotocol.spec.McpSchema;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.mcp.annotation.spring.ClientMcpAsyncHandlersRegistry;
import org.springframework.ai.mcp.annotation.spring.ClientMcpSyncHandlersRegistry;

/**
 * MCP 服务器管理器
 * <p>
 * 提供动态增删 MCP 服务器连接的功能
 *
 * @author Yangki Zhang
 * @since 1.0.0
 */
public class McpServerManager {

	private static final Logger logger = LoggerFactory.getLogger(McpServerManager.class);

	private final McpClientCommonProperties commonProperties;

	private final McpClientCommonProperties.ClientType clientType;

	private final Map<String, McpSyncClient> syncClientMap = new ConcurrentHashMap<>();

	private final Map<String, McpAsyncClient> asyncClientMap = new ConcurrentHashMap<>();

	private final McpSyncClientConfigurer syncClientConfigurer;

	private final McpAsyncClientConfigurer asyncClientConfigurer;

	private final ClientMcpSyncHandlersRegistry syncHandlersRegistry;

	private final ClientMcpAsyncHandlersRegistry asyncHandlersRegistry;

	public McpServerManager(
			McpClientCommonProperties commonProperties,
			McpSyncClientConfigurer syncClientConfigurer,
			McpAsyncClientConfigurer asyncClientConfigurer,
			ClientMcpSyncHandlersRegistry syncHandlersRegistry,
			ClientMcpAsyncHandlersRegistry asyncHandlersRegistry,
			List<McpSyncClient> initialSyncClients,
			List<McpAsyncClient> initialAsyncClients) {
		this.commonProperties = commonProperties;
		this.clientType = commonProperties.getType();
		this.syncClientConfigurer = syncClientConfigurer;
		this.asyncClientConfigurer = asyncClientConfigurer;
		this.syncHandlersRegistry = syncHandlersRegistry;
		this.asyncHandlersRegistry = asyncHandlersRegistry;

		// 初始化已有的客户端
		if (initialSyncClients != null) {
			initialSyncClients.forEach(client -> {
				String serverName = extractServerName(client);
				syncClientMap.put(serverName, client);
			});
		}

		if (initialAsyncClients != null) {
			initialAsyncClients.forEach(client -> {
				String serverName = extractServerName(client);
				asyncClientMap.put(serverName, client);
			});
		}
	}

	/**
	 * 添加新的 Stdio MCP 服务器连接
	 * @param serverName 服务器名称
	 * @param serverParameters 服务器参数
	 * @return 是否添加成功
	 */
	public boolean addStdioServer(String serverName, ServerParameters serverParameters) {
		if (isServerExists(serverName)) {
			logger.warn("Server {} already exists", serverName);
			return false;
		}

		try {
			StdioClientTransport transport = new StdioClientTransport(
					serverParameters,
					new JacksonMcpJsonMapper(new ObjectMapper())
			);

			return addServer(serverName, transport);
		} catch (Exception e) {
			logger.error("Failed to add stdio server: {}", serverName, e);
			return false;
		}
	}

	/**
	 * 添加新的 Stdio MCP 服务器连接（使用 builder）
	 * @param serverName 服务器名称
	 * @param command 服务器命令
	 * @param args 命令参数
	 * @param env 环境变量
	 * @return 是否添加成功
	 */
	public boolean addStdioServer(String serverName, String command, List<String> args, Map<String, String> env) {
		ServerParameters params = ServerParameters.builder(command)
				.args(args)
				.env(env)
				.build();
		return addStdioServer(serverName, params);
	}

	/**
	 * 添加新的 MCP 服务器连接
	 * @param serverName 服务器名称
	 * @param transport MCP 传输层
	 * @return 是否添加成功
	 */
	public boolean addServer(String serverName, McpClientTransport transport) {
		if (isServerExists(serverName)) {
			logger.warn("Server {} already exists", serverName);
			return false;
		}

		try {
			if (clientType == McpClientCommonProperties.ClientType.SYNC) {
				McpSyncClient client = createSyncClient(serverName, transport);
				if (commonProperties.isInitialized()) {
					client.initialize();
				}
				syncClientMap.put(serverName, client);
				logger.info("Successfully added sync server: {}", serverName);
				return true;
			} else {
				McpAsyncClient client = createAsyncClient(serverName, transport);
				if (commonProperties.isInitialized()) {
					client.initialize().block();
				}
				asyncClientMap.put(serverName, client);
				logger.info("Successfully added async server: {}", serverName);
				return true;
			}
		} catch (Exception e) {
			logger.error("Failed to add server: {}", serverName, e);
			return false;
		}
	}

	/**
	 * 移除 MCP 服务器连接
	 * @param serverName 服务器名称
	 * @return 是否移除成功
	 */
	public boolean removeServer(String serverName) {
		try {
			if (clientType == McpClientCommonProperties.ClientType.SYNC) {
				McpSyncClient client = syncClientMap.remove(serverName);
				if (client != null) {
					client.close();
					logger.info("Successfully removed sync server: {}", serverName);
					return true;
				}
			} else {
				McpAsyncClient client = asyncClientMap.remove(serverName);
				if (client != null) {
					client.close();
					logger.info("Successfully removed async server: {}", serverName);
					return true;
				}
			}
			logger.warn("Server {} not found", serverName);
			return false;
		} catch (Exception e) {
			logger.error("Failed to remove server: {}", serverName, e);
			return false;
		}
	}

	/**
	 * 重新连接服务器
	 * @param serverName 服务器名称
	 * @return 是否重连成功
	 */
	public boolean reconnectServer(String serverName) {
		try {
			if (clientType == McpClientCommonProperties.ClientType.SYNC) {
				McpSyncClient client = syncClientMap.get(serverName);
				if (client != null) {
					client.close();
					client.initialize();
					logger.info("Successfully reconnected sync server: {}", serverName);
					return true;
				}
			} else {
				McpAsyncClient client = asyncClientMap.get(serverName);
				if (client != null) {
					client.close();
					client.initialize().block();
					logger.info("Successfully reconnected async server: {}", serverName);
					return true;
				}
			}
			logger.warn("Server {} not found", serverName);
			return false;
		} catch (Exception e) {
			logger.error("Failed to reconnect server: {}", serverName, e);
			return false;
		}
	}

	/**
	 * 检查服务器是否存在
	 * @param serverName 服务器名称
	 * @return 是否存在
	 */
	public boolean isServerExists(String serverName) {
		return clientType == McpClientCommonProperties.ClientType.SYNC
				? syncClientMap.containsKey(serverName)
				: asyncClientMap.containsKey(serverName);
	}

	/**
	 * 获取同步客户端
	 * @param serverName 服务器名称
	 * @return 同步客户端，如果不存在则返回 null
	 */
	public McpSyncClient getSyncClient(String serverName) {
		return syncClientMap.get(serverName);
	}

	/**
	 * 获取异步客户端
	 * @param serverName 服务器名称
	 * @return 异步客户端，如果不存在则返回 null
	 */
	public McpAsyncClient getAsyncClient(String serverName) {
		return asyncClientMap.get(serverName);
	}

	/**
	 * 获取所有同步客户端
	 * @return 同步客户端列表
	 */
	public List<McpSyncClient> getAllSyncClients() {
		return List.copyOf(syncClientMap.values());
	}

	/**
	 * 获取所有异步客户端
	 * @return 异步客户端列表
	 */
	public List<McpAsyncClient> getAllAsyncClients() {
		return List.copyOf(asyncClientMap.values());
	}

	/**
	 * 关闭所有客户端连接
	 */
	public void closeAll() {
		syncClientMap.values().forEach(client -> {
			try {
				client.close();
			} catch (Exception e) {
				logger.error("Failed to close sync client", e);
			}
		});
		syncClientMap.clear();

		asyncClientMap.values().forEach(client -> {
			try {
				client.close();
			} catch (Exception e) {
				logger.error("Failed to close async client", e);
			}
		});
		asyncClientMap.clear();
	}

	private McpSyncClient createSyncClient(String serverName, McpClientTransport transport) {
		McpSchema.Implementation clientInfo = new McpSchema.Implementation(
				connectedClientName(commonProperties.getName(), serverName),
				serverName,
				commonProperties.getVersion()
		);

		McpClient.SyncSpec spec = McpClient.sync(transport)
				.clientInfo(clientInfo)
				.requestTimeout(commonProperties.getRequestTimeout());

		if (syncHandlersRegistry != null) {
			spec.sampling(samplingRequest -> syncHandlersRegistry.handleSampling(serverName, samplingRequest))
					.elicitation(elicitationRequest -> syncHandlersRegistry.handleElicitation(serverName, elicitationRequest))
					.loggingConsumer(loggingMessageNotification -> syncHandlersRegistry.handleLogging(serverName, loggingMessageNotification))
					.progressConsumer(progressNotification -> syncHandlersRegistry.handleProgress(serverName, progressNotification))
					.toolsChangeConsumer(newTools -> syncHandlersRegistry.handleToolListChanged(serverName, newTools))
					.promptsChangeConsumer(newPrompts -> syncHandlersRegistry.handlePromptListChanged(serverName, newPrompts))
					.resourcesChangeConsumer(newResources -> syncHandlersRegistry.handleResourceListChanged(serverName, newResources))
					.capabilities(syncHandlersRegistry.getCapabilities(serverName));
		}

		if (syncClientConfigurer != null) {
			spec = syncClientConfigurer.configure(serverName, spec);
		}

		return spec.build();
	}

	private McpAsyncClient createAsyncClient(String serverName, McpClientTransport transport) {
		McpSchema.Implementation clientInfo = new McpSchema.Implementation(
				connectedClientName(commonProperties.getName(), serverName),
				commonProperties.getVersion()
		);

		McpClient.AsyncSpec spec = McpClient.async(transport)
				.clientInfo(clientInfo)
				.requestTimeout(commonProperties.getRequestTimeout());

		if (asyncHandlersRegistry != null) {
			spec.sampling(samplingRequest -> asyncHandlersRegistry.handleSampling(serverName, samplingRequest))
					.elicitation(elicitationRequest -> asyncHandlersRegistry.handleElicitation(serverName, elicitationRequest))
					.loggingConsumer(loggingMessageNotification -> asyncHandlersRegistry.handleLogging(serverName, loggingMessageNotification))
					.progressConsumer(progressNotification -> asyncHandlersRegistry.handleProgress(serverName, progressNotification))
					.toolsChangeConsumer(newTools -> asyncHandlersRegistry.handleToolListChanged(serverName, newTools))
					.promptsChangeConsumer(newPrompts -> asyncHandlersRegistry.handlePromptListChanged(serverName, newPrompts))
					.resourcesChangeConsumer(newResources -> asyncHandlersRegistry.handleResourceListChanged(serverName, newResources))
					.capabilities(asyncHandlersRegistry.getCapabilities(serverName));
		}

		if (asyncClientConfigurer != null) {
			spec = asyncClientConfigurer.configure(serverName, spec);
		}

		return spec.build();
	}

	private String connectedClientName(String clientName, String serverConnectionName) {
		return clientName + " - " + serverConnectionName;
	}

	private String extractServerName(McpSyncClient client) {
		try {
			McpSchema.Implementation clientInfo = client.getClientInfo();
			if (clientInfo != null && clientInfo.name() != null) {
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
