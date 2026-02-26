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

/**
 * MCP 服务器信息
 *
 * @param name 服务器名称
 * @param type 服务器类型（INITIALIZED: 配置文件初始化的服务器, DYNAMIC: 动态添加的服务器）
 * @param connected 是否已连接
 * @param initialized 是否已初始化
 * @param toolCount 工具数量
 * @param resourceCount 资源数量
 * @param promptCount 提示词数量
 * @param tools 工具列表
 * @param serverInfo 服务器实现信息
 * @param capabilities 服务器能力（支持的操作）
 * @author Yangki Zhang
 * @since 1.0.0
 */
public record McpServerInfo(
		String name,
		ServerType type,
		boolean connected,
		boolean initialized,
		int toolCount,
		int resourceCount,
		int promptCount,
		List<String> tools,
		ServerImplementation serverInfo,
		ServerCapabilities capabilities
) {

	/**
	 * 服务器类型
	 */
	public enum ServerType {
		/**
		 * 配置文件初始化的服务器
		 * 限制：停止后无法重新启动（因为无法重新创建 transport），只能重启或移除
		 */
		INITIALIZED,
		
		/**
		 * 动态添加的服务器
		 * 支持完整的启动/停止/重启/移除操作
		 */
		DYNAMIC
	}

	/**
	 * 服务器能力（支持的操作）
	 *
	 * @param canStart 是否支持启动操作
	 * @param canStop 是否支持停止操作
	 * @param canRestart 是否支持重启操作
	 * @param canRemove 是否支持移除操作
	 */
	public record ServerCapabilities(
			boolean canStart,
			boolean canStop,
			boolean canRestart,
			boolean canRemove
	) {
		/**
		 * 初始化服务器的能力：不支持停止后重新启动，但支持重启和移除
		 */
		public static ServerCapabilities forInitializedServer(boolean isRunning) {
			return new ServerCapabilities(
					false,  // 不支持启动（因为无法重新创建 transport）
					isRunning,  // 运行中才能停止
					isRunning,  // 运行中才能重启
					true   // 始终支持移除
			);
		}

		/**
		 * 动态服务器的能力：支持所有操作
		 */
		public static ServerCapabilities forDynamicServer(boolean isRunning) {
			return new ServerCapabilities(
					!isRunning,  // 停止时才能启动
					isRunning,   // 运行中才能停止
					isRunning,   // 运行中才能重启
					true         // 始终支持移除
			);
		}
	}

	/**
	 * 服务器实现信息
	 *
	 * @param name 实现名称
	 * @param version 版本
	 */
	public record ServerImplementation(String name, String version) {
	}
}
