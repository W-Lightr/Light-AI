package cn.lightr.ai.core.engine;

import lombok.extern.slf4j.Slf4j;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * AI引擎注册表
 * 管理所有可用的AI引擎实例
 *
 * @author Lightr
 */
@Slf4j
public class AIEngineRegistry {

    /**
     * 引擎存储 Map<engineId, AIEngine>
     */
    private final Map<String, AIEngine> engines = new ConcurrentHashMap<>();

    /**
     * 注册引擎
     */
    public void register(String id, AIEngine engine) {
        if (id == null || engine == null) {
            log.warn("尝试注册无效的引擎: id={}, engine={}", id, engine);
            return;
        }

        // 初始化引擎
        engine.initialize();

        // 注册
        engines.put(id, engine);
        log.debug("RegisterAIEngine: {} (type: {}, name: {})", id, engine.getType(), engine.getName());
    }

    /**
     // * 获取引擎
     */
    public Optional<AIEngine> get(String id) {
        return Optional.ofNullable(engines.get(id));
    }

    /**
     * 检查引擎是否存在
     */
    public boolean has(String id) {
        return engines.containsKey(id);
    }

    /**
     * 注销引擎
     */
    public void unregister(String id) {
        AIEngine engine = engines.remove(id);
        if (engine != null) {
            engine.shutdown();
            log.debug("注销AI引擎: {}", id);
        }
    }

    /**
     * 获取所有引擎ID
     */
    public java.util.Set<String> getAllEngineIds() {
        return engines.keySet();
    }

    /**
     * 清空所有引擎
     */
    public void clear() {
        engines.values().forEach(AIEngine::shutdown);
        engines.clear();
        log.debug("清空所有AI引擎");
    }

    /**
     * 获取引擎数量
     */
    public int count() {
        return engines.size();
    }
}
