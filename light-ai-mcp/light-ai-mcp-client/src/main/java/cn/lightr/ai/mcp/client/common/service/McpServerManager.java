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

import cn.lightr.ai.mcp.client.common.autoconfigure.NamedClientMcpTransport;
import cn.lightr.ai.mcp.client.common.autoconfigure.configurer.McpAsyncClientConfigurer;
import cn.lightr.ai.mcp.client.common.autoconfigure.configurer.McpSyncClientConfigurer;
import cn.lightr.ai.mcp.client.common.autoconfigure.properties.McpClientCommonProperties;
import io.modelcontextprotocol.client.McpAsyncClient;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.ServerParameters;
import io.modelcontextprotocol.client.transport.StdioClientTransport;
import io.modelcontextprotocol.json.jackson3.JacksonMcpJsonMapper;
import io.modelcontextprotocol.spec.McpClientTransport;
import io.modelcontextprotocol.spec.McpSchema;
import tools.jackson.databind.json.JsonMapper;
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

	/**
	 * Transport 工厂接口，用于创建新的 transport 实例
	 */
	@FunctionalInterface
	public interface TransportFactory {
		McpClientTransport create();
	}

	/**
	 * 添加服务器结果
	 */
	public record AddServerResult(
			boolean success,
			AddServerError errorType,
			String serverName,
			String message) {

		/**
		 * 添加成功
		 */
		public static AddServerResult success(String serverName) {
			return new AddServerResult(true, null, serverName, null);
		}

		/**
		 * 添加失败
		 */
		public static AddServerResult failure(AddServerError errorType, String serverName, String message) {
			return new AddServerResult(false, errorType, serverName, message);
		}

		public boolean isSuccess() {
			return success;
		}

		public boolean isFailure() {
			return !success;
		}
	}

	/**
	 * 添加服务器错误类型
	 */
	public enum AddServerError {
		/**
		 * 服务器名已存在
		 */
		ALREADY_EXISTS,

		/**
		 * Transport 创建失败（如 URL 不可达、命令不存在）
		 */
		TRANSPORT_FAILED,

		/**
		 * 客户端初始化失败（包括客户端构造失败和 initialize() 调用失败）
		 */
		INIT_FAILED,

		/**
		 * 其他未知错误
		 */
		UNKNOWN
	}

	private final McpClientCommonProperties commonProperties;

	private final McpClientCommonProperties.ClientType clientType;

	private final Map<String, McpSyncClient> syncClientMap = new ConcurrentHashMap<>();

	private final Map<String, McpAsyncClient> asyncClientMap = new ConcurrentHashMap<>();

	// 保存服务器的传输层工厂，用于创建新的 transport
	private final Map<String, TransportFactory> transportFactoryMap = new ConcurrentHashMap<>();

	// 保存服务器的运行状态（true=运行中，false=已停止）
	private final Map<String, Boolean> serverStatusMap = new ConcurrentHashMap<>();

	// 保存服务器的类型（INITIALIZED=配置文件初始化, DYNAMIC=动态添加）
	private final Map<String, McpServerInfo.ServerType> serverTypeMap = new ConcurrentHashMap<>();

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
			List<McpAsyncClient> initialAsyncClients,
			List<NamedClientMcpTransport> initialTransports) {
		this.commonProperties = commonProperties;
		this.clientType = commonProperties.getType();
		this.syncClientConfigurer = syncClientConfigurer;
		this.asyncClientConfigurer = asyncClientConfigurer;
		this.syncHandlersRegistry = syncHandlersRegistry;
		this.asyncHandlersRegistry = asyncHandlersRegistry;

		// 注意：初始化的 transport 无法重用，所以初始化的服务器不支持停止后重新启动
		// 只能使用重启功能（会报错但这是 MCP SDK 的限制）
		// 如果需要完整的启动/停止功能，请使用动态添加的服务器
		if (initialTransports != null) {
			initialTransports.forEach(namedTransport -> {
				// 标记为初始化服务器（不支持停止后重新启动）
				serverTypeMap.put(namedTransport.name(), McpServerInfo.ServerType.INITIALIZED);
			});
		}

		// 初始化已有的客户端
		if (initialSyncClients != null) {
			initialSyncClients.forEach(client -> {
				String serverName = extractServerName(client);
				syncClientMap.put(serverName, client);
				// 如果客户端已初始化，标记为运行中
				if (client.isInitialized()) {
					serverStatusMap.put(serverName, true);
				}
				// 如果没有类型标记，默认为初始化服务器
				serverTypeMap.putIfAbsent(serverName, McpServerInfo.ServerType.INITIALIZED);
			});
		}

		if (initialAsyncClients != null) {
			initialAsyncClients.forEach(client -> {
				String serverName = extractServerName(client);
				asyncClientMap.put(serverName, client);
				// 如果客户端已初始化，标记为运行中
				if (client.isInitialized()) {
					serverStatusMap.put(serverName, true);
				}
				// 如果没有类型标记，默认为初始化服务器
				serverTypeMap.putIfAbsent(serverName, McpServerInfo.ServerType.INITIALIZED);
			});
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
	@Deprecated
	public boolean addStdioServer(String serverName, String command, List<String> args, Map<String, String> env) {
		ServerParameters params = ServerParameters.builder(command)
				.args(args)
				.env(env)
				.build();

		// 创建 transport 工厂，每次调用都会创建新的 transport 实例
		TransportFactory factory = () -> new StdioClientTransport(
				params,
				new JacksonMcpJsonMapper(new JsonMapper())
		);

		return addServerBoolean(serverName, factory);
	}

	/**
	 * 添加新的 SSE (Server-Sent Events) MCP 服务器连接（WebFlux 版本）
	 * @param serverName 服务器名称
	 * @param baseUrl 服务器基础 URL
	 * @param sseEndpoint SSE 端点路径（默认为 "/sse"）
	 * @return 是否添加成功
	 */
	@Deprecated
	public boolean addSseWebFluxServer(String serverName, String baseUrl, String sseEndpoint) {
		if (sseEndpoint == null || sseEndpoint.isEmpty()) {
			sseEndpoint = "/sse";
		}

		final String finalSseEndpoint = sseEndpoint;

		// 创建 transport 工厂
		TransportFactory factory = () -> {
			try {
				// 使用反射创建 WebFluxSseClientTransport
				Class<?> builderClass = Class.forName("org.springframework.ai.mcp.client.webflux.transport.WebFluxSseClientTransport$Builder");
				Class<?> webClientBuilderClass = Class.forName("org.springframework.web.reactive.function.client.WebClient$Builder");

				// 创建 WebClient.Builder
				Class<?> webClientClass = Class.forName("org.springframework.web.reactive.function.client.WebClient");
				java.lang.reflect.Method builderMethod = webClientClass.getMethod("builder");
				Object webClientBuilder = builderMethod.invoke(null);

				// 设置 baseUrl
				java.lang.reflect.Method baseUrlMethod = webClientBuilderClass.getMethod("baseUrl", String.class);
				webClientBuilder = baseUrlMethod.invoke(webClientBuilder, baseUrl);

				// 创建 transport builder（WebFluxSseClientTransport.Builder 为构造器创建）
				java.lang.reflect.Constructor<?> transportBuilderCtor = builderClass.getConstructor(webClientBuilderClass);
				Object transportBuilder = transportBuilderCtor.newInstance(webClientBuilder);

				// 设置 SSE 端点
				java.lang.reflect.Method sseEndpointMethod = transportBuilder.getClass().getMethod("sseEndpoint", String.class);
				transportBuilder = sseEndpointMethod.invoke(transportBuilder, finalSseEndpoint);

				// 设置 JSON mapper
				java.lang.reflect.Method jsonMapperMethod = transportBuilder.getClass().getMethod("jsonMapper",
						Class.forName("io.modelcontextprotocol.json.McpJsonMapper"));
				transportBuilder = jsonMapperMethod.invoke(transportBuilder, new JacksonMcpJsonMapper(new JsonMapper()));

				// 构建 transport
				java.lang.reflect.Method buildMethod = transportBuilder.getClass().getMethod("build");
				return (McpClientTransport) buildMethod.invoke(transportBuilder);
			} catch (Exception e) {
				throw new RuntimeException("Failed to create WebFluxSseClientTransport. " +
						"Make sure spring-webflux and mcp-spring-webflux libraries are available.", e);
			}
		};

		return addServerBoolean(serverName, factory);
	}

	/**
	 * 添加新的 Streamable HTTP MCP 服务器连接（WebFlux 版本）
	 * @param serverName 服务器名称
	 * @param baseUrl 服务器基础 URL
	 * @param endpoint Streamable HTTP 端点路径（默认为 "/mcp"）
	 * @return 是否添加成功
	 */
	@Deprecated
	public boolean addStreamableWebFluxServer(String serverName, String baseUrl, String endpoint) {
		if (endpoint == null || endpoint.isEmpty()) {
			endpoint = "/mcp";
		}

		final String finalEndpoint = endpoint;

		// 创建 transport 工厂
		TransportFactory factory = () -> {
			try {
				// 使用反射创建 WebClientStreamableHttpTransport
				Class<?> transportClass = Class.forName("org.springframework.ai.mcp.client.webflux.transport.WebClientStreamableHttpTransport");
				Class<?> webClientBuilderClass = Class.forName("org.springframework.web.reactive.function.client.WebClient$Builder");

				// 创建 WebClient.Builder
				Class<?> webClientClass = Class.forName("org.springframework.web.reactive.function.client.WebClient");
				java.lang.reflect.Method builderMethod = webClientClass.getMethod("builder");
				Object webClientBuilder = builderMethod.invoke(null);

				// 设置 baseUrl
				java.lang.reflect.Method baseUrlMethod = webClientBuilderClass.getMethod("baseUrl", String.class);
				webClientBuilder = baseUrlMethod.invoke(webClientBuilder, baseUrl);

				// 创建 transport builder
				java.lang.reflect.Method transportBuilderMethod = transportClass.getMethod("builder", webClientBuilderClass);
				Object transportBuilder = transportBuilderMethod.invoke(null, webClientBuilder);

				// 设置端点
				java.lang.reflect.Method endpointMethod = transportBuilder.getClass().getMethod("endpoint", String.class);
				transportBuilder = endpointMethod.invoke(transportBuilder, finalEndpoint);

				// 设置 JSON mapper
				java.lang.reflect.Method jsonMapperMethod = transportBuilder.getClass().getMethod("jsonMapper",
						Class.forName("io.modelcontextprotocol.json.McpJsonMapper"));
				transportBuilder = jsonMapperMethod.invoke(transportBuilder, new JacksonMcpJsonMapper(new JsonMapper()));

				// 构建 transport
				java.lang.reflect.Method buildMethod = transportBuilder.getClass().getMethod("build");
				return (McpClientTransport) buildMethod.invoke(transportBuilder);
			} catch (Exception e) {
				throw new RuntimeException("Failed to create WebClientStreamableHttpTransport. " +
						"Make sure spring-webflux and mcp-spring-webflux libraries are available.", e);
			}
		};

		return addServerBoolean(serverName, factory);
	}

	/**
	 * 添加新的 MCP 服务器连接
	 * @param serverName 服务器名称
	 * @param transportFactory Transport 工厂
	 * @return 添加结果，包含成功/失败状态和错误类型
	 */
	public AddServerResult addServer(String serverName, TransportFactory transportFactory) {
		if (isServerExists(serverName)) {
			logger.warn("Server {} already exists", serverName);
			return AddServerResult.failure(AddServerError.ALREADY_EXISTS, serverName,
					"Server '" + serverName + "' already exists");
		}

		boolean transportCreated = false;
		boolean clientCreated = false;
		boolean clientInitialized = false;

		try {
			// 保存 transport 工厂
			transportFactoryMap.put(serverName, transportFactory);
			serverStatusMap.put(serverName, false); // 初始状态为停止
			serverTypeMap.put(serverName, McpServerInfo.ServerType.DYNAMIC); // 标记为动态添加的服务器

			// 创建新的 transport 实例
			McpClientTransport transport = transportFactory.create();
			transportCreated = true;

			if (clientType == McpClientCommonProperties.ClientType.SYNC) {
				McpSyncClient client = createSyncClient(serverName, transport);
				clientCreated = true;
				if (commonProperties.isInitialized()) {
					client.initialize();
					clientInitialized = true;
					serverStatusMap.put(serverName, true); // 标记为运行中
				}
				syncClientMap.put(serverName, client);
				logger.info("Successfully added sync server: {}", serverName);
				return AddServerResult.success(serverName);
			} else {
				McpAsyncClient client = createAsyncClient(serverName, transport);
				clientCreated = true;
				if (commonProperties.isInitialized()) {
					client.initialize().block();
					clientInitialized = true;
					serverStatusMap.put(serverName, true); // 标记为运行中
				}
				asyncClientMap.put(serverName, client);
				logger.info("Successfully added async server: {}", serverName);
				return AddServerResult.success(serverName);
			}
		} catch (Exception e) {
			logger.error("Failed to add server: {}", serverName, e);
			// 清理失败的信息
			transportFactoryMap.remove(serverName);
			serverStatusMap.remove(serverName);
			serverTypeMap.remove(serverName);

			// 根据失败阶段分类错误
			AddServerError errorType = classifyAddError(transportCreated, clientCreated, clientInitialized);
			return AddServerResult.failure(errorType, serverName, e.getMessage());
		}
	}

	private AddServerError classifyAddError(boolean transportCreated, boolean clientCreated, boolean clientInitialized) {
		if (!transportCreated) {
			return AddServerError.TRANSPORT_FAILED;
		}
		if (!clientCreated) {
			return AddServerError.INIT_FAILED;
		}
		if (commonProperties.isInitialized() && !clientInitialized) {
			return AddServerError.INIT_FAILED;
		}
		return AddServerError.UNKNOWN;
	}

	/**
	 * 兼容 deprecated 方法的 boolean 返回，内部委托 {@link #addServer(String, TransportFactory)}
	 */
	private boolean addServerBoolean(String serverName, TransportFactory transportFactory) {
		return addServer(serverName, transportFactory).isSuccess();
	}

	/**
	 * 移除 MCP 服务器（完全删除，包括配置）
	 * @param serverName 服务器名称
	 * @return 是否移除成功
	 */
	public boolean removeServer(String serverName) {
		try {
			if (clientType == McpClientCommonProperties.ClientType.SYNC) {
				McpSyncClient client = syncClientMap.remove(serverName);
				if (client != null) {
					try {
						client.close();
					} catch (Exception e) {
						logger.warn("Failed to close sync client for {}: {}", serverName, e.getMessage());
					}
				}
			} else {
				McpAsyncClient client = asyncClientMap.remove(serverName);
				if (client != null) {
					try {
						client.close();
					} catch (Exception e) {
						logger.warn("Failed to close async client for {}: {}", serverName, e.getMessage());
					}
				}
			}

			// 完全清理所有信息
			boolean hadFactory = transportFactoryMap.remove(serverName) != null;
			serverStatusMap.remove(serverName);
			serverTypeMap.remove(serverName);

			if (hadFactory) {
				logger.info("Successfully removed server: {}", serverName);
				return true;
			} else {
				logger.warn("Server {} not found", serverName);
				return false;
			}
		} catch (Exception e) {
			logger.error("Failed to remove server: {}", serverName, e);
			return false;
		}
	}

	/**
	 * 停止 MCP 服务器（关闭连接但保留配置）
	 * @param serverName 服务器名称
	 * @return 是否停止成功
	 */
	public boolean stopServer(String serverName) {
		try {
			if (!isServerExists(serverName)) {
				logger.warn("Server {} not found", serverName);
				return false;
			}

			Boolean isRunning = serverStatusMap.get(serverName);
			if (isRunning == null || !isRunning) {
				logger.warn("Server {} is already stopped", serverName);
				return false;
			}

			if (clientType == McpClientCommonProperties.ClientType.SYNC) {
				McpSyncClient client = syncClientMap.get(serverName);
				if (client != null) {
					client.close();
					serverStatusMap.put(serverName, false);
					logger.info("Successfully stopped sync server: {}", serverName);
					return true;
				}
			} else {
				McpAsyncClient client = asyncClientMap.get(serverName);
				if (client != null) {
					client.close();
					serverStatusMap.put(serverName, false);
					logger.info("Successfully stopped async server: {}", serverName);
					return true;
				}
			}

			logger.warn("Server {} client not found", serverName);
			return false;
		} catch (Exception e) {
			logger.error("Failed to stop server: {}", serverName, e);
			return false;
		}
	}

	/**
	 * 启动 MCP 服务器（启动已停止的服务器）
	 * @param serverName 服务器名称
	 * @return 是否启动成功
	 */
	public boolean startServer(String serverName) {
		try {
			if (!isServerExists(serverName)) {
				logger.warn("Server {} not found, cannot start", serverName);
				return false;
			}

			// 检查服务器类型
			McpServerInfo.ServerType serverType = serverTypeMap.get(serverName);
			if (serverType == McpServerInfo.ServerType.INITIALIZED) {
				logger.error("Cannot start initialized server '{}'. Initialized servers from configuration files " +
						"do not support stop/start operations because their transport sessions cannot be recreated. " +
						"Please use restart() instead, or remove and re-add the server as a dynamic server.", serverName);
				throw new UnsupportedOperationException(
						"Initialized servers do not support start operation. Use restart() or add as dynamic server.");
			}

			Boolean isRunning = serverStatusMap.get(serverName);
			if (isRunning != null && isRunning) {
				logger.warn("Server {} is already running", serverName);
				return false;
			}

			// 获取 transport 工厂并创建新的 transport 实例
			TransportFactory factory = transportFactoryMap.get(serverName);
			if (factory == null) {
				logger.error("Transport factory for server {} not found, cannot start", serverName);
				return false;
			}

			// 创建新的 transport 实例
			McpClientTransport transport = factory.create();

			if (clientType == McpClientCommonProperties.ClientType.SYNC) {
				// 创建新客户端
				McpSyncClient newClient = createSyncClient(serverName, transport);
				newClient.initialize();
				syncClientMap.put(serverName, newClient);
				serverStatusMap.put(serverName, true);
				logger.info("Successfully started sync server: {}", serverName);
				return true;
			} else {
				// 创建新客户端
				McpAsyncClient newClient = createAsyncClient(serverName, transport);
				newClient.initialize().block();
				asyncClientMap.put(serverName, newClient);
				serverStatusMap.put(serverName, true);
				logger.info("Successfully started async server: {}", serverName);
				return true;
			}
		} catch (Exception e) {
			logger.error("Failed to start server: {}", serverName, e);
			serverStatusMap.put(serverName, false);
			return false;
		}
	}

	/**
	 * 重启服务器（先停止再启动）
	 * @param serverName 服务器名称
	 * @return 是否重启成功
	 */
	public boolean restartServer(String serverName) {
		try {
			if (!isServerExists(serverName)) {
				logger.warn("Server {} not found, cannot restart", serverName);
				return false;
			}

			// 获取 transport 工厂
			TransportFactory factory = transportFactoryMap.get(serverName);
			if (factory == null) {
				logger.error("Transport factory for server {} not found, cannot restart", serverName);
				return false;
			}

			if (clientType == McpClientCommonProperties.ClientType.SYNC) {
				// 关闭旧客户端
				McpSyncClient oldClient = syncClientMap.get(serverName);
				if (oldClient != null) {
					try {
						oldClient.close();
					} catch (Exception e) {
						logger.warn("Failed to close old sync client for {}: {}", serverName, e.getMessage());
					}
				}

				// 创建新的 transport 和客户端
				McpClientTransport transport = factory.create();
				McpSyncClient newClient = createSyncClient(serverName, transport);
				newClient.initialize();
				syncClientMap.put(serverName, newClient);
				serverStatusMap.put(serverName, true);
				logger.info("Successfully restarted sync server: {}", serverName);
				return true;
			} else {
				// 关闭旧客户端
				McpAsyncClient oldClient = asyncClientMap.get(serverName);
				if (oldClient != null) {
					try {
						oldClient.close();
					} catch (Exception e) {
						logger.warn("Failed to close old async client for {}: {}", serverName, e.getMessage());
					}
				}

				// 创建新的 transport 和客户端
				McpClientTransport transport = factory.create();
				McpAsyncClient newClient = createAsyncClient(serverName, transport);
				newClient.initialize().block();
				asyncClientMap.put(serverName, newClient);
				serverStatusMap.put(serverName, true);
				logger.info("Successfully restarted async server: {}", serverName);
				return true;
			}
		} catch (Exception e) {
			logger.error("Failed to restart server: {}", serverName, e);
			serverStatusMap.put(serverName, false);
			return false;
		}
	}

	/**
	 * 检查服务器是否存在
	 * @param serverName 服务器名称
	 * @return 是否存在
	 */
	public boolean isServerExists(String serverName) {
		return transportFactoryMap.containsKey(serverName);
	}

	/**
	 * 检查服务器是否正在运行
	 * @param serverName 服务器名称
	 * @return 是否正在运行
	 */
	public boolean isServerRunning(String serverName) {
		Boolean status = serverStatusMap.get(serverName);
		return status != null && status;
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

		// 清理所有信息
		transportFactoryMap.clear();
		serverStatusMap.clear();
	}

	/**
	 * 停止所有服务器
	 */
	public void stopAll() {
		syncClientMap.values().forEach(client -> {
			try {
				client.close();
			} catch (Exception e) {
				logger.error("Failed to close sync client", e);
			}
		});

		asyncClientMap.values().forEach(client -> {
			try {
				client.close();
			} catch (Exception e) {
				logger.error("Failed to close async client", e);
			}
		});

		// 标记所有服务器为停止状态
		serverStatusMap.replaceAll((k, v) -> false);
		logger.info("All servers stopped");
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

	/**
	 * 获取服务器类型
	 * @param serverName 服务器名称
	 * @return 服务器类型，如果服务器不存在则返回 null
	 */
	public McpServerInfo.ServerType getServerType(String serverName) {
		return serverTypeMap.get(serverName);
	}
}
