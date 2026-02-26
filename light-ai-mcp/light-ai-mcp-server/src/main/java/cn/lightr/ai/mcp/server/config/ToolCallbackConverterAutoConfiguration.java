package cn.lightr.ai.mcp.server.config;

import cn.lightr.ai.mcp.server.properties.McpServerProperties;
import io.modelcontextprotocol.server.McpServerFeatures;
import org.springframework.ai.mcp.McpToolUtils;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.util.CollectionUtils;
import org.springframework.util.MimeType;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * ToolCallback 转换器自动配置（有状态服务器：SSE/STREAMABLE/STDIO）
 *
 * <p>将 Spring AI {@link ToolCallback} 转换为 MCP {@link McpServerFeatures.SyncToolSpecification}
 * 或 {@link McpServerFeatures.AsyncToolSpecification}，注入到核心服务器。
 *
 * @author Lightr
 */
@AutoConfiguration
@EnableConfigurationProperties(McpServerProperties.class)
@Conditional(McpServerCoreAutoConfiguration.NonStatelessCondition.class)
@ConditionalOnProperty(prefix = McpServerProperties.CONFIG_PREFIX, name = "enabled", havingValue = "true", matchIfMissing = true)
public class ToolCallbackConverterAutoConfiguration {
    /**
     * 创建同步工具规格列表。
     * <p>聚合所有 ToolCallback 来源并转换为 {@link McpServerFeatures.SyncToolSpecification}。
     */
    @Bean
    @ConditionalOnProperty(prefix = McpServerProperties.CONFIG_PREFIX, name = "type", havingValue = "SYNC",
            matchIfMissing = true)
    public List<McpServerFeatures.SyncToolSpecification> syncTools(ObjectProvider<List<ToolCallback>> toolCalls,
                                                                   List<ToolCallback> toolCallbackList, ObjectProvider<List<ToolCallbackProvider>> tcbProviderList,
                                                                   ObjectProvider<ToolCallbackProvider> tcbProviders, McpServerProperties serverProperties) {

        List<ToolCallback> tools = this.aggregateToolCallbacks(toolCalls, toolCallbackList, tcbProviderList,
                tcbProviders);

        return this.toSyncToolSpecifications(tools, serverProperties);
    }

    /**
     * 将 ToolCallback 列表转换为同步工具规格，按工具名去重。
     * <p>{@code toolResponseMimeType} 可按工具名单独指定响应内容类型。
     */
    private List<McpServerFeatures.SyncToolSpecification> toSyncToolSpecifications(List<ToolCallback> tools,
                                                                                   McpServerProperties serverProperties) {

        // 按工具名去重，保留首次出现的同名工具
        return tools.stream()
                .collect(Collectors.toMap(tool -> tool.getToolDefinition().name(), tool -> tool,
                        (existing, replacement) -> existing))
                .values()
                .stream()
                .map(tool -> {
                    String toolName = tool.getToolDefinition().name();
                    MimeType mimeType = (serverProperties.getToolResponseMimeType().containsKey(toolName))
                            ? MimeType.valueOf(serverProperties.getToolResponseMimeType().get(toolName)) : null;
                    return McpToolUtils.toSyncToolSpecification(tool, mimeType);
                })
                .toList();
    }

    /**
     * 创建异步工具规格列表。
     */
    @Bean
    @ConditionalOnProperty(prefix = McpServerProperties.CONFIG_PREFIX, name = "type", havingValue = "ASYNC")
    public List<McpServerFeatures.AsyncToolSpecification> asyncTools(ObjectProvider<List<ToolCallback>> toolCalls,
                                                                     List<ToolCallback> toolCallbacksList, ObjectProvider<List<ToolCallbackProvider>> tcbProviderList,
                                                                     ObjectProvider<ToolCallbackProvider> tcbProviders, McpServerProperties serverProperties) {

        List<ToolCallback> tools = this.aggregateToolCallbacks(toolCalls, toolCallbacksList, tcbProviderList,
                tcbProviders);

        return this.toAsyncToolSpecification(tools, serverProperties);
    }

    private List<McpServerFeatures.AsyncToolSpecification> toAsyncToolSpecification(List<ToolCallback> tools,
                                                                                    McpServerProperties serverProperties) {
        // 按工具名去重，保留首次出现的同名工具
        return tools.stream()
                .collect(Collectors.toMap(tool -> tool.getToolDefinition().name(), tool -> tool,
                        (existing, replacement) -> existing))
                .values()
                .stream()
                .map(tool -> {
                    String toolName = tool.getToolDefinition().name();
                    MimeType mimeType = (serverProperties.getToolResponseMimeType().containsKey(toolName))
                            ? MimeType.valueOf(serverProperties.getToolResponseMimeType().get(toolName)) : null;
                    return McpToolUtils.toAsyncToolSpecification(tool, mimeType);
                })
                .toList();
    }

    /**
     * 聚合所有 ToolCallback 来源：
     * <ul>
     *   <li>直接注册的 {@code List<ToolCallback>} Bean</li>
     *   <li>单个 {@code ToolCallback} Bean 列表</li>
     *   <li>{@code ToolCallbackProvider} 提供的工具（去重后展开）</li>
     * </ul>
     */
    private List<ToolCallback> aggregateToolCallbacks(ObjectProvider<List<ToolCallback>> toolCalls,
                                                      List<ToolCallback> toolCallbackList, ObjectProvider<List<ToolCallbackProvider>> tcbProviderList,
                                                      ObjectProvider<ToolCallbackProvider> tcbProviders) {

        // 合并两种来源的 ToolCallbackProvider 并去重
        List<ToolCallbackProvider> totalToolCallbackProviders = new ArrayList<>(
                tcbProviderList.stream().flatMap(List::stream).toList());
        totalToolCallbackProviders.addAll(tcbProviders.stream().toList());
        totalToolCallbackProviders = totalToolCallbackProviders.stream().distinct().toList();

        List<ToolCallback> tools = new ArrayList<>(toolCalls.stream().flatMap(List::stream).toList());

        if (!CollectionUtils.isEmpty(toolCallbackList)) {
            tools.addAll(toolCallbackList);
        }

        List<ToolCallback> providerToolCallbacks = totalToolCallbackProviders.stream()
                .map(pr -> List.of(pr.getToolCallbacks()))
                .flatMap(List::stream)
                .filter(fc -> fc instanceof ToolCallback)
                .map(fc -> (ToolCallback) fc)
                .toList();

        tools.addAll(providerToolCallbacks);
        return tools;
    }
}
