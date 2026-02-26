package cn.lightr.ai.mcp.server.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * MCP Server 变更通知配置属性
 *
 * <p>控制工具、资源、提示词变更时是否向客户端发送通知。
 *
 * @author Lightr
 */
@ConfigurationProperties(prefix = "lightr.ai.mcp.server.notifications")
public class McpServerChangeNotificationProperties {

    /**
     * 是否在资源变更时通知客户端
     * 仅当服务器具有资源能力时有效
     */
    private boolean resourceChangeNotification = true;

    /**
     * 是否在工具变更时通知客户端
     * 仅当服务器具有工具能力时有效
     */
    private boolean toolChangeNotification = true;

    /**
     * 是否在提示词变更时通知客户端
     * 仅当服务器具有提示词能力时有效
     */
    private boolean promptChangeNotification = true;

    public boolean isResourceChangeNotification() {
        return resourceChangeNotification;
    }

    public void setResourceChangeNotification(boolean resourceChangeNotification) {
        this.resourceChangeNotification = resourceChangeNotification;
    }

    public boolean isToolChangeNotification() {
        return toolChangeNotification;
    }

    public void setToolChangeNotification(boolean toolChangeNotification) {
        this.toolChangeNotification = toolChangeNotification;
    }

    public boolean isPromptChangeNotification() {
        return promptChangeNotification;
    }

    public void setPromptChangeNotification(boolean promptChangeNotification) {
        this.promptChangeNotification = promptChangeNotification;
    }
}
