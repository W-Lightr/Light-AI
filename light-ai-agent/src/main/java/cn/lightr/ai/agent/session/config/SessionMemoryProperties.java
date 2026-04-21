package cn.lightr.ai.agent.session.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Session Memory 配置属性
 *
 * 配置前缀：lightr.ai.agent.session-memory
 * 作为 AgentProperties 的嵌套配置
 *
 * @author Lightr
 */
@Data
@ConfigurationProperties(prefix = "lightr.ai.agent.session-memory")
public class SessionMemoryProperties {

    /**
     * 是否启用 Session Memory
     */
    private boolean enabled = true;

    /**
     * 存储类型: IN_MEMORY, FILE
     */
    private String storageType = "IN_MEMORY";

    /**
     * 文件存储路径（FILE 类型）
     */
    private String fileStoragePath = "./.claude/session-memory";

    /**
     * 提取间隔步数
     */
    private int extractionIntervalSteps = 5;

    /**
     * 提取延迟（毫秒）
     */
    private int extractionDelayMs = 500;

    /**
     * 触发提取的最小 Token 数
     */
    private int minTokensBetweenExtraction = 40000;

    /**
     * 触发提取的最小工具调用数
     */
    private int minToolCallsBetweenExtraction = 10;

    /**
     * Section 最大 Token 数
     */
    private int maxSectionTokens = 2000;

    /**
     * 总最大 Token 数
     */
    private int maxTotalTokens = 12000;

    /**
     * 注入触发 Token 数
     */
    private int injectionTriggerTokens = 80000;

    /**
     * 注入目标 Token 数
     */
    private int injectionTargetTokens = 15000;

    /**
     * 异步提取线程池大小
     */
    private int extractionThreadPoolSize = 2;

    /**
     * 获取压缩触发阈值
     */
    public int getCompressionTriggerTokens() {
        return minTokensBetweenExtraction;
    }
}