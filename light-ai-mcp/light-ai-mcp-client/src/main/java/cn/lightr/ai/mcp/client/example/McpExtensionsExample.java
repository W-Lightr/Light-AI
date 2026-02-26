package cn.lightr.ai.mcp.client.example;

import cn.lightr.ai.mcp.client.common.service.McpServerInfo;
import cn.lightr.ai.mcp.client.common.service.McpServerInfoService;
import cn.lightr.ai.mcp.client.common.service.McpServerManager;
import io.modelcontextprotocol.client.transport.ServerParameters;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * MCP 扩展功能使用示例
 *
 */
@Component
public class McpExtensionsExample {

	@Autowired
	private McpServerInfoService mcpServerInfoService;

	@Autowired
	private McpServerManager mcpServerManager;

	/**
	 * 示例：获取所有服务器信息
	 */
	public void getAllServersExample() {
		List<McpServerInfo> allServers = mcpServerInfoService.getAllServerInfo();

		System.out.println("=== 所有 MCP 服务器信息 ===");
		for (McpServerInfo server : allServers) {
			System.out.println("服务器名称: " + server.name());
			System.out.println("连接状态: " + (server.connected() ? "已连接" : "未连接"));
			System.out.println("初始化状态: " + (server.initialized() ? "已初始化" : "未初始化"));
			System.out.println("工具数量: " + server.toolCount());
			System.out.println("资源数量: " + server.resourceCount());
			System.out.println("提示词数量: " + server.promptCount());
			System.out.println("服务器实现: " + server.serverInfo().name() + " v" + server.serverInfo().version());
			System.out.println("可用工具: " + String.join(", ", server.tools()));
			System.out.println("---");
		}
	}

	/**
	 * 示例：获取统计信息
	 */
	public void getStatisticsExample() {
		System.out.println("=== MCP 服务器统计信息 ===");
		System.out.println("服务器总数: " + mcpServerInfoService.getServerCount());
		System.out.println("工具总数: " + mcpServerInfoService.getTotalToolCount());
		System.out.println("资源总数: " + mcpServerInfoService.getTotalResourceCount());
		System.out.println("提示词总数: " + mcpServerInfoService.getTotalPromptCount());

		List<String> allTools = mcpServerInfoService.getAllToolNames();
		System.out.println("所有可用工具: " + String.join(", ", allTools));
	}

	/**
	 * 示例：检查特定服务器状态
	 */
	public void checkServerStatusExample(String serverName) {
		boolean connected = mcpServerInfoService.isServerConnected(serverName);
		System.out.println("服务器 " + serverName + " 连接状态: " + (connected ? "已连接" : "未连接"));

		if (connected) {
			McpServerInfo info = mcpServerInfoService.getServerInfo(serverName);
			System.out.println("工具数量: " + info.toolCount());
			System.out.println("可用工具: " + String.join(", ", info.tools()));
		}
	}

	/**
	 * 示例：动态添加 Stdio 服务器
	 */
	public void addStdioServerExample() {
		String serverName = "my-new-server";

		// 方式1: 使用便捷方法
		boolean success = mcpServerManager.addStdioServer(
				serverName,
				"/path/to/mcp-server",  // 服务器可执行文件路径
				List.of("--port=8080", "--mode=production"),  // 命令行参数
				Map.of("API_KEY", "your-api-key", "DEBUG", "false")  // 环境变量
		);

		// 方式2: 使用 ServerParameters builder
		// ServerParameters params = ServerParameters.builder("/path/to/mcp-server")
		//         .args(List.of("--port=8080", "--mode=production"))
		//         .env(Map.of("API_KEY", "your-api-key", "DEBUG", "false"))
		//         .build();
		// boolean success = mcpServerManager.addStdioServer(serverName, params);

		if (success) {
			System.out.println("成功添加服务器: " + serverName);

			// 验证服务器已添加
			boolean exists = mcpServerManager.isServerExists(serverName);
			System.out.println("服务器存在: " + exists);
		} else {
			System.out.println("添加服务器失败: " + serverName);
		}
	}

	/**
	 * 示例：移除服务器
	 */
	public void removeServerExample(String serverName) {
		boolean success = mcpServerManager.removeServer(serverName);

		if (success) {
			System.out.println("成功移除服务器: " + serverName);
		} else {
			System.out.println("移除服务器失败: " + serverName);
		}
	}

	/**
	 * 示例：重新连接服务器
	 */
	public void reconnectServerExample(String serverName) {
		boolean success = mcpServerManager.reconnectServer(serverName);

		if (success) {
			System.out.println("成功重连服务器: " + serverName);
		} else {
			System.out.println("重连服务器失败: " + serverName);
		}
	}

	/**
	 * 示例：完整的服务器管理流程
	 */
	public void completeWorkflowExample() {
		// 1. 查看当前所有服务器
		System.out.println("步骤 1: 查看当前服务器");
		getAllServersExample();

		// 2. 添加新服务器
		System.out.println("\n步骤 2: 添加新服务器");
		String newServerName = "dynamic-server";
		mcpServerManager.addStdioServer(
				newServerName,
				"echo",
				List.of("test"),
				null
		);

		// 3. 验证服务器已添加
		System.out.println("\n步骤 3: 验证服务器");
		checkServerStatusExample(newServerName);

		// 4. 获取更新后的统计信息
		System.out.println("\n步骤 4: 更新后的统计信息");
		getStatisticsExample();

		// 5. 移除服务器
		System.out.println("\n步骤 5: 移除服务器");
		removeServerExample(newServerName);

		// 6. 最终统计
		System.out.println("\n步骤 6: 最终统计");
		getStatisticsExample();
	}
}
