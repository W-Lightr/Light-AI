package cn.lightr.ai.mcp.server.config;

import cn.lightr.ai.mcp.server.properties.McpServerProperties;
import io.modelcontextprotocol.server.McpStatelessServerFeatures;
import org.springframework.ai.mcp.McpToolUtils;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.AllNestedConditions;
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
 * ToolCallback 转换器自动配置（无状态服务器：STATELESS）
 *
 * <p>将 Spring AI {@link ToolCallback} 转换为 MCP 无状态服务器的
 * {@link McpStatelessServerFeatures.SyncToolSpecification} 或
 * {@link McpStatelessServerFeatures.AsyncToolSpecification}。
 *
 * @author Lightr
 */
@AutoConfiguration
@EnableConfigurationProperties(McpServerProperties.class)
@Conditional(McpServerStatelessCondition.class)
@ConditionalOnProperty(prefix = McpServerProperties.CONFIG_PREFIX, name = "enabled", havingValue = "true", matchIfMissing = true)
public class StatelessToolCallbackConverterAutoConfiguration {

    @Bean
    @ConditionalOnProperty(prefix = McpServerProperties.CONFIG_PREFIX, name = "type", havingValue = "SYNC", matchIfMissing = true)
    public List<McpStatelessServerFeatures.SyncToolSpecification> syncTools(
            ObjectProvider<List<ToolCallback>> toolCalls,
            List<ToolCallback> toolCallbackList,
            ObjectProvider<List<ToolCallbackProvider>> tcbProviderList,
            ObjectProvider<ToolCallbackProvider> tcbProviders,
            McpServerProperties props) {

        List<ToolCallback> tools = aggregateToolCallbacks(toolCalls, toolCallbackList, tcbProviderList, tcbProviders);
        return toSyncToolSpecifications(tools, props);
    }

    @Bean
    @ConditionalOnProperty(prefix = McpServerProperties.CONFIG_PREFIX, name = "type", havingValue = "ASYNC")
    public List<McpStatelessServerFeatures.AsyncToolSpecification> asyncTools(
            ObjectProvider<List<ToolCallback>> toolCalls,
            List<ToolCallback> toolCallbackList,
            ObjectProvider<List<ToolCallbackProvider>> tcbProviderList,
            ObjectProvider<ToolCallbackProvider> tcbProviders,
            McpServerProperties props) {

        List<ToolCallback> tools = aggregateToolCallbacks(toolCalls, toolCallbackList, tcbProviderList, tcbProviders);
        return toAsyncToolSpecifications(tools, props);
    }

    private List<McpStatelessServerFeatures.SyncToolSpecification> toSyncToolSpecifications(
            List<ToolCallback> tools, McpServerProperties props) {
        return tools.stream()
                .collect(Collectors.toMap(
                        t -> t.getToolDefinition().name(), t -> t, (a, b) -> a))
                .values().stream()
                .map(tool -> {
                    String name = tool.getToolDefinition().name();
                    MimeType mime = props.getToolResponseMimeType().containsKey(name)
                            ? MimeType.valueOf(props.getToolResponseMimeType().get(name)) : null;
                    return McpToolUtils.toStatelessSyncToolSpecification(tool, mime);
                })
                .toList();
    }

    private List<McpStatelessServerFeatures.AsyncToolSpecification> toAsyncToolSpecifications(
            List<ToolCallback> tools, McpServerProperties props) {
        return tools.stream()
                .collect(Collectors.toMap(
                        t -> t.getToolDefinition().name(), t -> t, (a, b) -> a))
                .values().stream()
                .map(tool -> {
                    String name = tool.getToolDefinition().name();
                    MimeType mime = props.getToolResponseMimeType().containsKey(name)
                            ? MimeType.valueOf(props.getToolResponseMimeType().get(name)) : null;
                    return McpToolUtils.toStatelessAsyncToolSpecification(tool, mime);
                })
                .toList();
    }

    private List<ToolCallback> aggregateToolCallbacks(
            ObjectProvider<List<ToolCallback>> toolCalls,
            List<ToolCallback> toolCallbackList,
            ObjectProvider<List<ToolCallbackProvider>> tcbProviderList,
            ObjectProvider<ToolCallbackProvider> tcbProviders) {

        List<ToolCallbackProvider> providers = new ArrayList<>(
                tcbProviderList.stream().flatMap(List::stream).toList());
        providers.addAll(tcbProviders.stream().toList());
        providers = providers.stream().distinct().toList();

        List<ToolCallback> tools = new ArrayList<>(toolCalls.stream().flatMap(List::stream).toList());
        if (!CollectionUtils.isEmpty(toolCallbackList)) {
            tools.addAll(toolCallbackList);
        }
        providers.stream()
                .map(p -> List.of(p.getToolCallbacks()))
                .flatMap(List::stream)
                .filter(tc -> tc instanceof ToolCallback)
                .map(tc -> (ToolCallback) tc)
                .forEach(tools::add);

        return tools;
    }
    public static class ToolCallbackConverterCondition extends AllNestedConditions {

        public ToolCallbackConverterCondition() {
            super(ConfigurationPhase.PARSE_CONFIGURATION);
        }

        @ConditionalOnProperty(prefix = McpServerProperties.CONFIG_PREFIX, name = "enabled", havingValue = "true",
                matchIfMissing = true)
        static class McpServerEnabledCondition {

        }

        @ConditionalOnProperty(prefix = McpServerProperties.CONFIG_PREFIX, name = "tool-callback-converter",
                havingValue = "true", matchIfMissing = true)
        static class ToolCallbackConvertCondition {

        }

    }
}

