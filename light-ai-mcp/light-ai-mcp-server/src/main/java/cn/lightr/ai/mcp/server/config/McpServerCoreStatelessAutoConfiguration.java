package cn.lightr.ai.mcp.server.config;

import cn.lightr.ai.mcp.server.properties.McpServerProperties;
import io.modelcontextprotocol.server.McpServer;
import io.modelcontextprotocol.server.McpStatelessAsyncServer;
import io.modelcontextprotocol.server.McpStatelessServerFeatures.AsyncCompletionSpecification;
import io.modelcontextprotocol.server.McpStatelessServerFeatures.AsyncPromptSpecification;
import io.modelcontextprotocol.server.McpStatelessServerFeatures.AsyncResourceSpecification;
import io.modelcontextprotocol.server.McpStatelessServerFeatures.AsyncResourceTemplateSpecification;
import io.modelcontextprotocol.server.McpStatelessServerFeatures.AsyncToolSpecification;
import io.modelcontextprotocol.server.McpStatelessServerFeatures.SyncCompletionSpecification;
import io.modelcontextprotocol.server.McpStatelessServerFeatures.SyncPromptSpecification;
import io.modelcontextprotocol.server.McpStatelessServerFeatures.SyncResourceSpecification;
import io.modelcontextprotocol.server.McpStatelessServerFeatures.SyncResourceTemplateSpecification;
import io.modelcontextprotocol.server.McpStatelessServerFeatures.SyncToolSpecification;
import io.modelcontextprotocol.server.McpStatelessSyncServer;
import io.modelcontextprotocol.spec.McpSchema;
import io.modelcontextprotocol.spec.McpServerTransportProvider;
import io.modelcontextprotocol.spec.McpStatelessServerTransport;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.AllNestedConditions;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.core.env.Environment;
import org.springframework.util.CollectionUtils;
import org.springframework.web.context.support.StandardServletEnvironment;

import java.util.ArrayList;
import java.util.List;

/**
 * MCP 无状态服务器核心自动配置。
 *
 * <p>负责创建无状态 MCP 服务器实例（{@link McpStatelessSyncServer} 或 {@link McpStatelessAsyncServer}），
 * 与 {@link McpServerCoreAutoConfiguration} 对应，区别在于：
 * <ul>
 *   <li>使用 {@link McpStatelessServerTransport} 而非 {@link McpServerTransportProvider}</li>
 *   <li>所有功能规格类型来自 {@code McpStatelessServerFeatures}</li>
 *   <li>能力声明中变更通知均为 {@code false}（无状态模式无法推送通知）</li>
 * </ul>
 *
 * @author Lightr
 */
@AutoConfiguration(afterName = {
        "cn.lightr.ai.mcp.server.config.StatelessToolCallbackConverterAutoConfiguration",
        "cn.lightr.ai.mcp.server.config.McpServerStatelessAutoConfiguration"
})
@EnableConfigurationProperties(McpServerProperties.class)
@Conditional(McpServerStatelessCondition.class)
public class McpServerCoreStatelessAutoConfiguration {

    private static final Logger log = LoggerFactory.getLogger(McpServerCoreStatelessAutoConfiguration.class);

    @Bean
    public McpSchema.ServerCapabilities.Builder statelessCapabilitiesBuilder() {
        return McpSchema.ServerCapabilities.builder();
    }
    /**
     * 创建无状态同步 MCP 服务器。
     *
     * <p>注意：无状态服务器的所有能力声明中变更通知均强制为 {@code false}，
     * 因为无状态模式下没有持久连接，无法向客户端推送通知。
     */
    @Bean
    @ConditionalOnProperty(prefix = McpServerProperties.CONFIG_PREFIX, name = "type", havingValue = "SYNC", matchIfMissing = true)
    public McpStatelessSyncServer mcpStatelessSyncServer(
            McpStatelessServerTransport transport,
            McpSchema.ServerCapabilities.Builder capabilitiesBuilder,
            McpServerProperties props,
            ObjectProvider<List<SyncToolSpecification>> tools,
            ObjectProvider<List<SyncResourceSpecification>> resources,
            ObjectProvider<List<SyncResourceTemplateSpecification>> resourceTemplates,
            ObjectProvider<List<SyncPromptSpecification>> prompts,
            ObjectProvider<List<SyncCompletionSpecification>> completions,
            Environment environment) {

        McpSchema.Implementation serverInfo = new McpSchema.Implementation(props.getName(), props.getVersion());
        McpServer.StatelessSyncSpecification serverBuilder = McpServer.sync(transport).serverInfo(serverInfo);

        McpServerProperties.Capabilities caps = props.getCapabilities();

        if (caps.isTool()) {
            capabilitiesBuilder.tools(false);
            List<SyncToolSpecification> toolSpecs = new ArrayList<>(tools.stream().flatMap(List::stream).toList());
            if (!CollectionUtils.isEmpty(toolSpecs)) {
                serverBuilder.tools(toolSpecs);
                log.info("Registered {} stateless sync tools", toolSpecs.size());
            }
        }

        if (caps.isResource()) {
            capabilitiesBuilder.resources(false, false);
            List<SyncResourceSpecification> resourceSpecs = resources.stream().flatMap(List::stream).toList();
            if (!CollectionUtils.isEmpty(resourceSpecs)) {
                serverBuilder.resources(resourceSpecs);
                log.info("Registered {} stateless sync resources", resourceSpecs.size());
            }
            List<SyncResourceTemplateSpecification> templateSpecs = resourceTemplates.stream().flatMap(List::stream).toList();
            if (!CollectionUtils.isEmpty(templateSpecs)) {
                serverBuilder.resourceTemplates(templateSpecs);
                log.info("Registered {} stateless sync resource templates", templateSpecs.size());
            }
        }

        if (caps.isPrompt()) {
            capabilitiesBuilder.prompts(false);
            List<SyncPromptSpecification> promptSpecs = prompts.stream().flatMap(List::stream).toList();
            if (!CollectionUtils.isEmpty(promptSpecs)) {
                serverBuilder.prompts(promptSpecs);
                log.info("Registered {} stateless sync prompts", promptSpecs.size());
            }
        }

        if (caps.isCompletion()) {
            capabilitiesBuilder.completions();
            List<SyncCompletionSpecification> completionSpecs = completions.stream().flatMap(List::stream).toList();
            if (!CollectionUtils.isEmpty(completionSpecs)) {
                serverBuilder.completions(completionSpecs);
                log.info("Registered {} stateless sync completions", completionSpecs.size());
            }
        }

        serverBuilder.capabilities(capabilitiesBuilder.build());
        serverBuilder.instructions(props.getInstructions());
        serverBuilder.requestTimeout(props.getRequestTimeout());

        if (environment instanceof StandardServletEnvironment) {
            serverBuilder.immediateExecution(true);
        }

        log.info("McpStatelessSyncServer created: {} v{}", props.getName(), props.getVersion());
        return serverBuilder.build();
    }

    @Bean
    @ConditionalOnProperty(prefix = McpServerProperties.CONFIG_PREFIX, name = "type", havingValue = "ASYNC")
    public McpStatelessAsyncServer mcpStatelessAsyncServer(
            McpStatelessServerTransport transport,
            McpSchema.ServerCapabilities.Builder capabilitiesBuilder,
            McpServerProperties props,
            ObjectProvider<List<AsyncToolSpecification>> tools,
            ObjectProvider<List<AsyncResourceSpecification>> resources,
            ObjectProvider<List<AsyncResourceTemplateSpecification>> resourceTemplates,
            ObjectProvider<List<AsyncPromptSpecification>> prompts,
            ObjectProvider<List<AsyncCompletionSpecification>> completions) {

        McpSchema.Implementation serverInfo = new McpSchema.Implementation(props.getName(), props.getVersion());
        McpServer.StatelessAsyncSpecification serverBuilder = McpServer.async(transport).serverInfo(serverInfo);

        McpServerProperties.Capabilities caps = props.getCapabilities();

        if (caps.isTool()) {
            capabilitiesBuilder.tools(false);
            List<AsyncToolSpecification> toolSpecs = new ArrayList<>(tools.stream().flatMap(List::stream).toList());
            if (!CollectionUtils.isEmpty(toolSpecs)) {
                serverBuilder.tools(toolSpecs);
                log.info("Registered {} stateless async tools", toolSpecs.size());
            }
        }

        if (caps.isResource()) {
            capabilitiesBuilder.resources(false, false);
            List<AsyncResourceSpecification> resourceSpecs = resources.stream().flatMap(List::stream).toList();
            if (!CollectionUtils.isEmpty(resourceSpecs)) {
                serverBuilder.resources(resourceSpecs);
                log.info("Registered {} stateless async resources", resourceSpecs.size());
            }
            List<AsyncResourceTemplateSpecification> templateSpecs = resourceTemplates.stream().flatMap(List::stream).toList();
            if (!CollectionUtils.isEmpty(templateSpecs)) {
                serverBuilder.resourceTemplates(templateSpecs);
                log.info("Registered {} stateless async resource templates", templateSpecs.size());
            }
        }

        if (caps.isPrompt()) {
            capabilitiesBuilder.prompts(false);
            List<AsyncPromptSpecification> promptSpecs = prompts.stream().flatMap(List::stream).toList();
            if (!CollectionUtils.isEmpty(promptSpecs)) {
                serverBuilder.prompts(promptSpecs);
                log.info("Registered {} stateless async prompts", promptSpecs.size());
            }
        }

        if (caps.isCompletion()) {
            capabilitiesBuilder.completions();
            List<AsyncCompletionSpecification> completionSpecs = completions.stream().flatMap(List::stream).toList();
            if (!CollectionUtils.isEmpty(completionSpecs)) {
                serverBuilder.completions(completionSpecs);
                log.info("Registered {} stateless async completions", completionSpecs.size());
            }
        }

        serverBuilder.capabilities(capabilitiesBuilder.build());
        serverBuilder.instructions(props.getInstructions());
        serverBuilder.requestTimeout(props.getRequestTimeout());

        log.info("McpStatelessAsyncServer created: {} v{}", props.getName(), props.getVersion());
        return serverBuilder.build();
    }
    /**
     * 激活条件：MCP 服务器已启用且传输协议为 STATELESS。
     */
    public static class EnabledStatelessServerCondition extends AllNestedConditions {

        public EnabledStatelessServerCondition() {
            super(ConfigurationPhase.PARSE_CONFIGURATION);
        }

        @ConditionalOnProperty(prefix = McpServerProperties.CONFIG_PREFIX, name = "enabled", havingValue = "true",
                matchIfMissing = true)
        static class McpServerEnabledCondition {

        }

        @ConditionalOnProperty(prefix = McpServerProperties.CONFIG_PREFIX, name = "protocol", havingValue = "STATELESS",
                matchIfMissing = false)
        static class StatelessEnabledCondition {

        }

    }
}

