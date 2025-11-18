package cn.lightr.ai.core.config.source;

import cn.lightr.ai.core.config.ProviderConfig;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.List;

/**
 * 配置变化事件
 *
 * @author Lightr
 */
@Data
@Builder
public class ConfigChangeEvent {

    /** 变化类型 */
    private ChangeType type;

    /** 新配置列表 */
    private List<ProviderConfig> newConfigs;

    /** 旧配置列表 */
    private List<ProviderConfig> oldConfigs;

    /** 变化时间 */
    private Instant timestamp;

    /** 配置源名称 */
    private String sourceName;

    /**
     * 配置变化类型
     */
    public enum ChangeType {
        /** 新增配置 */
        ADDED,

        /** 修改配置 */
        MODIFIED,

        /** 删除配置 */
        DELETED,

        /** 完全重新加载 */
        RELOADED
    }
}
