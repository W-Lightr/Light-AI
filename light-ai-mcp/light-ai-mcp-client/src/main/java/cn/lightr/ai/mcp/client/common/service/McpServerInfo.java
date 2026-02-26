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
 * @param connected 是否已连接
 * @param initialized 是否已初始化
 * @param toolCount 工具数量
 * @param resourceCount 资源数量
 * @param promptCount 提示词数量
 * @param tools 工具列表
 * @param serverInfo 服务器实现信息
 * @author Yangki Zhang
 * @since 1.0.0
 */
public record McpServerInfo(
		String name,
		boolean connected,
		boolean initialized,
		int toolCount,
		int resourceCount,
		int promptCount,
		List<String> tools,
		ServerImplementation serverInfo
) {

	/**
	 * 服务器实现信息
	 *
	 * @param name 实现名称
	 * @param version 版本
	 */
	public record ServerImplementation(String name, String version) {
	}
}
