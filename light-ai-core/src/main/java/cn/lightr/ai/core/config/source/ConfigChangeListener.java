package cn.lightr.ai.core.config.source;

/**
 * 配置变化监听器
 *
 * @author Lightr
 */
@FunctionalInterface
public interface ConfigChangeListener {

    /**
     * 配置变化回调
     *
     * @param event 变化事件
     */
    void onConfigChanged(ConfigChangeEvent event);
}
