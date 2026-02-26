package cn.lightr.ai.mcp.server.config;

import org.springframework.boot.autoconfigure.condition.AllNestedConditions;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

/**
 * 条件：MCP 服务器已启用且传输类型为 Stateless
 *
 * <p>用于确保无状态服务器（Stateless Server）仅在 STATELESS 传输模式下激活。
 *
 * @author Lightr
 */
public class McpServerStatelessCondition extends AllNestedConditions {

    public McpServerStatelessCondition() {
        super(ConfigurationPhase.PARSE_CONFIGURATION);
    }

    @ConditionalOnProperty(prefix = "lightr.ai.mcp.server", name = "enabled", havingValue = "true",
            matchIfMissing = true)
    static class McpServerEnabledCondition {
    }

    @ConditionalOnProperty(prefix = "lightr.ai.mcp.server", name = "transport", havingValue = "STATELESS")
    static class StatelessEnabledCondition {
    }
}
