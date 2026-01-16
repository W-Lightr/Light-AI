package cn.lightr.ai.core.config.source;

import cn.lightr.ai.core.config.ProviderConfig;

import java.util.List;

/**
 * Provider配置源接口
 * 用户可以实现此接口从不同数据源加载配置
 *
 * 支持的数据源：
 * - JSON文件（默认实现）
 * - 数据库
 * - 配置中心（Nacos、Apollo等）
 * - 远程API
 *
 * @author Lightr
 */
public interface ProviderConfigSource {

    /**
     * 加载所有Provider配置
     *
     * @return Provider配置列表
     */
    List<ProviderConfig> loadConfigs();

    /**
     * 获取配置源名称
     * 用于日志和标识
     *
     * @return 配置源名称
     */
    String getSourceName();

    /**
     * 获取配置源优先级
     * 数字越小优先级越高
     * 多个配置源时按优先级顺序加载
     *
     * @return 优先级（默认100）
     */
    default int getPriority() {
        return 100;
    }
}
