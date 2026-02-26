package cn.lightr.ai.mcp.server.config;

import cn.lightr.ai.mcp.server.properties.McpServerChangeNotificationProperties;
import cn.lightr.ai.mcp.server.properties.McpServerProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.modelcontextprotocol.json.jackson.JacksonMcpJsonMapper;
import io.modelcontextprotocol.server.McpAsyncServer;
import io.modelcontextprotocol.server.McpAsyncServerExchange;
import io.modelcontextprotocol.server.McpServer;
import io.modelcontextprotocol.server.McpServerFeatures.AsyncCompletionSpecification;
import io.modelcontextprotocol.server.McpServerFeatures.AsyncPromptSpecification;
import io.modelcontextprotocol.server.McpServerFeatures.AsyncResourceSpecification;
import io.modelcontextprotocol.server.McpServerFeatures.AsyncResourceTemplateSpecification;
import io.modelcontextprotocol.server.McpServerFeatures.AsyncToolSpecification;
import io.modelcontextprotocol.server.McpServerFeatures.SyncCompletionSpecification;
import io.modelcontextprotocol.server.McpServerFeatures.SyncPromptSpecification;
import io.modelcontextprotocol.server.McpServerFeatures.SyncResourceSpecification;
import io.modelcontextprotocol.server.McpServerFeatures.SyncResourceTemplateSpecification;
import io.modelcontextprotocol.server.McpServerFeatures.SyncToolSpecification;
import io.modelcontextprotocol.server.McpSyncServer;
import io.modelcontextprotocol.server.McpSyncServerExchange;
import io.modelcontextprotocol.server.transport.StdioServerTransportProvider;
import io.modelcontextprotocol.spec.McpSchema;
import io.modelcontextprotocol.spec.McpServerTransportProvider;
import io.modelcontextprotocol.spec.McpServerTransportProviderBase;
import io.modelcontextprotocol.spec.McpStreamableServerTransportProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.AnyNestedCondition;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.core.env.Environment;
import org.springframework.util.CollectionUtils;
import org.springframework.web.context.support.StandardServletEnvironment;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;

/**
 * MCP Server 核心自动配置（有状态服务器：SSE / STREAMABLE / STDIO）
 *
 * <p>STATELESS 模式由 {@link McpServerStatelessAutoConfiguration} 单独处理。
 * <p>工具规格通过 {@link ObjectProvider} 注入，由 {@link ToolCallbackConverterAutoConfiguration}
 * 负责将 Spring AI ToolCallback 转换为对应的 ToolSpecification。
 *
 * @author Lightr
 */
@AutoConfiguration(afterName = {
        "cn.lightr.ai.mcp.server.config.ToolCallbackConverterAutoConfiguration",
        "cn.lightr.ai.mcp.server.config.McpServerSseAutoConfiguration",
        "cn.lightr.ai.mcp.server.config.McpServerStreamableAutoConfiguration",
        "cn.lightr.ai.mcp.server.config.McpServerStdioAutoConfiguration"
})
@EnableConfigurationProperties({McpServerProperties.class, McpServerChangeNotificationProperties.class})
@ConditionalOnProperty(prefix = McpServerProperties.CONFIG_PREFIX, name = "enabled", havingValue = "true", matchIfMissing = true)
@Conditional(McpServerCoreAutoConfiguration.NonStatelessCondition.class)
public class McpServerCoreAutoConfiguration {

    private static final Logger log = LoggerFactory.getLogger(McpServerCoreAutoConfiguration.class);
    /**
     * 默认 STDIO 传输提供者。
     * <p>当没有其他传输 Bean 时回退到 STDIO，通过 {@code @ConditionalOnMissingBean}
     * 保证不会覆盖已由传输层配置类注册的 SSE/Streamable 传输提供者。
     */
    @Bean
    @ConditionalOnMissingBean
    public McpServerTransportProviderBase stdioServerTransport(
            @Qualifier("mcpServerObjectMapper") ObjectMapper objectMapper) {
        return new StdioServerTransportProvider(new JacksonMcpJsonMapper(objectMapper));
    }

    @Bean
    @ConditionalOnMissingBean
    public McpSchema.ServerCapabilities.Builder capabilitiesBuilder() {
        return McpSchema.ServerCapabilities.builder();
    }

    @Bean
    @ConditionalOnProperty(prefix = McpServerProperties.CONFIG_PREFIX, name = "type", havingValue = "SYNC", matchIfMissing = true)
    public McpSyncServer mcpSyncServer(
            McpServerTransportProviderBase transportProvider,
            McpSchema.ServerCapabilities.Builder capabilitiesBuilder,
            McpServerProperties props,
            McpServerChangeNotificationProperties notifProps,
            ObjectProvider<List<SyncToolSpecification>> tools,
            ObjectProvider<List<SyncResourceSpecification>> resources,
            ObjectProvider<List<SyncResourceTemplateSpecification>> resourceTemplates,
            ObjectProvider<List<SyncPromptSpecification>> prompts,
            ObjectProvider<List<SyncCompletionSpecification>> completions,
            ObjectProvider<BiConsumer<McpSyncServerExchange, List<McpSchema.Root>>> rootsChangeConsumer,
            Environment environment) {

        McpSchema.Implementation serverInfo = new McpSchema.Implementation(props.getName(),
                props.getVersion());

        McpServer.SyncSpecification serverBuilder;
        if (transportProvider instanceof McpStreamableServerTransportProvider) {
            serverBuilder = McpServer.sync((McpStreamableServerTransportProvider) transportProvider);
        } else {
            serverBuilder = McpServer.sync((McpServerTransportProvider) transportProvider);
        }
        serverBuilder.serverInfo(serverInfo);

        McpServerProperties.Capabilities caps = props.getCapabilities();
        // 注册工具能力：向客户端声明支持工具调用，并根据配置决定是否发送工具变更通知
        if (caps.isTool()) {
            capabilitiesBuilder.tools(notifProps.isToolChangeNotification());
            List<SyncToolSpecification> toolSpecs = new ArrayList<>(tools.stream().flatMap(List::stream).toList());
            if (!CollectionUtils.isEmpty(toolSpecs)) {
                serverBuilder.tools(toolSpecs);
                log.info("Registered {} sync tools", toolSpecs.size());
            }
        }

        if (caps.isResource()) {
            capabilitiesBuilder.resources(false, notifProps.isResourceChangeNotification());
            List<SyncResourceSpecification> resourceSpecs = resources.stream().flatMap(List::stream).toList();
            if (!CollectionUtils.isEmpty(resourceSpecs)) {
                serverBuilder.resources(resourceSpecs);
                log.info("Registered {} sync resources", resourceSpecs.size());
            }
            List<SyncResourceTemplateSpecification> templateSpecs = resourceTemplates.stream().flatMap(List::stream).toList();
            if (!CollectionUtils.isEmpty(templateSpecs)) {
                serverBuilder.resourceTemplates(templateSpecs);
                log.info("Registered {} sync resource templates", templateSpecs.size());
            }
        }

        if (caps.isPrompt()) {
            capabilitiesBuilder.prompts(notifProps.isPromptChangeNotification());
            List<SyncPromptSpecification> promptSpecs = prompts.stream().flatMap(List::stream).toList();
            if (!CollectionUtils.isEmpty(promptSpecs)) {
                serverBuilder.prompts(promptSpecs);
                log.info("Registered {} sync prompts", promptSpecs.size());
            }
        }

        if (caps.isCompletion()) {
            capabilitiesBuilder.completions();
            List<SyncCompletionSpecification> completionSpecs = completions.stream().flatMap(List::stream).toList();
            if (!CollectionUtils.isEmpty(completionSpecs)) {
                serverBuilder.completions(completionSpecs);
                log.info("Registered {} sync completions", completionSpecs.size());
            }
        }
        // 注册根目录变更处理器（可选）：客户端工作目录发生变化时回调
        rootsChangeConsumer.ifAvailable(consumer -> {
            serverBuilder.rootsChangeHandler(consumer);
            log.info("Registered roots change consumer");
        });

        serverBuilder.capabilities(capabilitiesBuilder.build());
        serverBuilder.instructions(props.getInstructions());
        serverBuilder.requestTimeout(props.getRequestTimeout());

        if (environment instanceof StandardServletEnvironment) {
            serverBuilder.immediateExecution(true);
        }

        log.info("McpSyncServer created: {} v{}", props.getName(), props.getVersion());
        return serverBuilder.build();
    }
    /**
     * 创建异步有状态 MCP 服务器。
     *
     * <p>与同步版本逻辑相同，区别在于所有规格类型为 Async 变体，
     * rootsChangeHandler 需包装为返回 {@link Mono} 的函数。
     */
    @Bean
    @ConditionalOnProperty(prefix = McpServerProperties.CONFIG_PREFIX, name = "type", havingValue = "ASYNC")
    public McpAsyncServer mcpAsyncServer(
            McpServerTransportProviderBase transportProvider,
            McpSchema.ServerCapabilities.Builder capabilitiesBuilder,
            McpServerProperties props,
            McpServerChangeNotificationProperties notifProps,
            ObjectProvider<List<AsyncToolSpecification>> tools,
            ObjectProvider<List<AsyncResourceSpecification>> resources,
            ObjectProvider<List<AsyncResourceTemplateSpecification>> resourceTemplates,
            ObjectProvider<List<AsyncPromptSpecification>> prompts,
            ObjectProvider<List<AsyncCompletionSpecification>> completions,
            ObjectProvider<BiConsumer<McpAsyncServerExchange, List<McpSchema.Root>>> rootsChangeConsumer) {

        McpSchema.Implementation serverInfo = new McpSchema.Implementation(props.getName(), props.getVersion());

        McpServer.AsyncSpecification serverBuilder;
        if (transportProvider instanceof McpStreamableServerTransportProvider) {
            serverBuilder = McpServer.async((McpStreamableServerTransportProvider) transportProvider);
        } else {
            serverBuilder = McpServer.async((McpServerTransportProvider) transportProvider);
        }
        serverBuilder.serverInfo(serverInfo);

        McpServerProperties.Capabilities caps = props.getCapabilities();

        if (caps.isTool()) {
            capabilitiesBuilder.tools(notifProps.isToolChangeNotification());
            List<AsyncToolSpecification> toolSpecs = new ArrayList<>(tools.stream().flatMap(List::stream).toList());
            if (!CollectionUtils.isEmpty(toolSpecs)) {
                serverBuilder.tools(toolSpecs);
                log.info("Registered {} async tools", toolSpecs.size());
            }
        }

        if (caps.isResource()) {
            capabilitiesBuilder.resources(false, notifProps.isResourceChangeNotification());
            List<AsyncResourceSpecification> resourceSpecs = resources.stream().flatMap(List::stream).toList();
            if (!CollectionUtils.isEmpty(resourceSpecs)) {
                serverBuilder.resources(resourceSpecs);
                log.info("Registered {} async resources", resourceSpecs.size());
            }
            List<AsyncResourceTemplateSpecification> templateSpecs = resourceTemplates.stream().flatMap(List::stream).toList();
            if (!CollectionUtils.isEmpty(templateSpecs)) {
                serverBuilder.resourceTemplates(templateSpecs);
                log.info("Registered {} async resource templates", templateSpecs.size());
            }
        }

        if (caps.isPrompt()) {
            capabilitiesBuilder.prompts(notifProps.isPromptChangeNotification());
            List<AsyncPromptSpecification> promptSpecs = prompts.stream().flatMap(List::stream).toList();
            if (!CollectionUtils.isEmpty(promptSpecs)) {
                serverBuilder.prompts(promptSpecs);
                log.info("Registered {} async prompts", promptSpecs.size());
            }
        }

        if (caps.isCompletion()) {
            capabilitiesBuilder.completions();
            List<AsyncCompletionSpecification> completionSpecs = completions.stream().flatMap(List::stream).toList();
            if (!CollectionUtils.isEmpty(completionSpecs)) {
                serverBuilder.completions(completionSpecs);
                log.info("Registered {} async completions", completionSpecs.size());
            }
        }

        rootsChangeConsumer.ifAvailable(consumer -> {
            BiFunction<McpAsyncServerExchange, List<McpSchema.Root>, Mono<Void>> asyncConsumer =
                    (exchange, roots) -> {
                        consumer.accept(exchange, roots);
                        return Mono.empty();
                    };
            serverBuilder.rootsChangeHandler(asyncConsumer);
            log.info("Registered roots change consumer");
        });

        serverBuilder.capabilities(capabilitiesBuilder.build());
        serverBuilder.instructions(props.getInstructions());
        serverBuilder.requestTimeout(props.getRequestTimeout());

        log.info("McpAsyncServer created: {} v{}", props.getName(), props.getVersion());
        return serverBuilder.build();
    }

    public static class NonStatelessCondition extends AnyNestedCondition {
        public NonStatelessCondition() {
            super(ConfigurationPhase.PARSE_CONFIGURATION);
        }

        @ConditionalOnProperty(prefix = McpServerProperties.CONFIG_PREFIX, name = "transport", havingValue = "SSE", matchIfMissing = true)
        static class SseCondition {}

        @ConditionalOnProperty(prefix = McpServerProperties.CONFIG_PREFIX, name = "transport", havingValue = "STREAMABLE")
        static class StreamableCondition {}

        @ConditionalOnProperty(prefix = McpServerProperties.CONFIG_PREFIX, name = "transport", havingValue = "STDIO")
        static class StdioCondition {}
    }
}

