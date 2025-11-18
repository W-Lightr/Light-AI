# 动态配置加载方案设计

## 需求分析

### 核心需求
1. **多数据源支持**：默认从本地JSON文件读取，用户可扩展从数据库读取
2. **动态更新**：配置变化时自动重新加载，无需重启应用
3. **热更新引擎**：模型名称等配置改变时，自动重建AI引擎

### 技术挑战
- Spring AI的自动配置是静态的（基于application.yml）
- 需要绕过Spring AI的自动配置，手动创建Bean
- 需要监听配置变化并动态刷新

## 架构设计

```
┌──────────────────────────────────────────────┐
│         配置变化触发源                        │
│  • 文件监听（JSON文件改变）                   │
│  • 定时轮询（数据库）                         │
│  • 手动刷新接口                               │
└──────────────────────────────────────────────┘
                    ↓
┌──────────────────────────────────────────────┐
│    ProviderConfigSource (配置源接口)          │
│  • loadConfigs() - 加载所有配置               │
│  • watchChanges() - 监听变化                  │
└──────────────────────────────────────────────┘
         ↓                           ↓
┌──────────────────┐      ┌──────────────────┐
│JsonConfigSource  │      │DatabaseConfig    │
│(默认实现)        │      │Source(用户实现)  │
└──────────────────┘      └──────────────────┘
                    ↓
┌──────────────────────────────────────────────┐
│    DynamicProviderManager (动态管理器)        │
│  • 监听配置变化                               │
│  • 对比新旧配置                               │
│  • 增量更新引擎                               │
└──────────────────────────────────────────────┘
                    ↓
┌──────────────────────────────────────────────┐
│         ProviderFactory                       │
│  • initializeProvider() - 创建新引擎          │
│  • reloadProvider() - 重新加载引擎            │
│  • removeProvider() - 移除引擎                │
└──────────────────────────────────────────────┘
```

## 核心接口设计

### 1. ProviderConfigSource (配置源接口)

```java
/**
 * Provider配置源接口
 * 用户可以实现此接口从不同数据源加载配置
 */
public interface ProviderConfigSource {
    
    /**
     * 加载所有Provider配置
     * @return Provider配置列表
     */
    List<ProviderConfig> loadConfigs();
    
    /**
     * 获取配置源名称
     */
    String getSourceName();
    
    /**
     * 是否支持监听变化
     */
    default boolean supportsWatch() {
        return false;
    }
    
    /**
     * 注册变化监听器
     * @param listener 变化监听器
     */
    default void watchChanges(ConfigChangeListener listener) {
        throw new UnsupportedOperationException("Watch not supported");
    }
}
```

### 2. ConfigChangeListener (变化监听器)

```java
/**
 * 配置变化监听器
 */
@FunctionalInterface
public interface ConfigChangeListener {
    
    /**
     * 配置变化回调
     * @param event 变化事件
     */
    void onConfigChanged(ConfigChangeEvent event);
}

/**
 * 配置变化事件
 */
@Data
@Builder
public class ConfigChangeEvent {
    
    /** 变化类型 */
    private ChangeType type;
    
    /** 新配置 */
    private List<ProviderConfig> newConfigs;
    
    /** 旧配置 */
    private List<ProviderConfig> oldConfigs;
    
    /** 变化时间 */
    private Instant timestamp;
    
    public enum ChangeType {
        ADDED,      // 新增
        MODIFIED,   // 修改
        DELETED,    // 删除
        RELOADED    // 完全重新加载
    }
}
```

## 实现组件

### 1. JsonConfigSource (JSON文件配置源)

```java
@Component
@ConditionalOnProperty(name = "lightr.ai.config.source", havingValue = "json", matchIfMissing = true)
public class JsonConfigSource implements ProviderConfigSource {
    
    private final ObjectMapper objectMapper;
    private final String configPath;
    private FileWatchService fileWatchService;
    
    @Value("${lightr.ai.config.file:classpath:ai-providers.json}")
    public JsonConfigSource(ObjectMapper objectMapper, @Value("${lightr.ai.config.file}") String configPath) {
        this.objectMapper = objectMapper;
        this.configPath = configPath;
    }
    
    @Override
    public List<ProviderConfig> loadConfigs() {
        try {
            Resource resource = new DefaultResourceLoader().getResource(configPath);
            ProvidersConfig config = objectMapper.readValue(
                resource.getInputStream(), 
                ProvidersConfig.class
            );
            return config.getProviders();
        } catch (IOException e) {
            log.error("Failed to load config from: {}", configPath, e);
            return Collections.emptyList();
        }
    }
    
    @Override
    public boolean supportsWatch() {
        return !configPath.startsWith("classpath:");
    }
    
    @Override
    public void watchChanges(ConfigChangeListener listener) {
        if (!supportsWatch()) {
            throw new UnsupportedOperationException("Classpath resources cannot be watched");
        }
        
        Path path = Paths.get(configPath);
        fileWatchService = new FileWatchService(path, () -> {
            List<ProviderConfig> newConfigs = loadConfigs();
            ConfigChangeEvent event = ConfigChangeEvent.builder()
                .type(ConfigChangeEvent.ChangeType.RELOADED)
                .newConfigs(newConfigs)
                .timestamp(Instant.now())
                .build();
            listener.onConfigChanged(event);
        });
        fileWatchService.start();
    }
    
    @PreDestroy
    public void destroy() {
        if (fileWatchService != null) {
            fileWatchService.stop();
        }
    }
}

@Data
class ProvidersConfig {
    private List<ProviderConfig> providers;
}
```

### 2. DatabaseConfigSource (数据库配置源示例)

```java
/**
 * 数据库配置源（用户可选实现）
 */
@Component
@ConditionalOnProperty(name = "lightr.ai.config.source", havingValue = "database")
public class DatabaseConfigSource implements ProviderConfigSource {
    
    private final ProviderConfigRepository repository;
    private final ScheduledExecutorService scheduler;
    private ConfigChangeListener listener;
    private List<ProviderConfig> lastConfigs = new ArrayList<>();
    
    public DatabaseConfigSource(ProviderConfigRepository repository) {
        this.repository = repository;
        this.scheduler = Executors.newSingleThreadScheduledExecutor();
    }
    
    @Override
    public List<ProviderConfig> loadConfigs() {
        // 从数据库加载
        return repository.findAllEnabled();
    }
    
    @Override
    public String getSourceName() {
        return "database";
    }
    
    @Override
    public boolean supportsWatch() {
        return true;
    }
    
    @Override
    public void watchChanges(ConfigChangeListener listener) {
        this.listener = listener;
        
        // 定时轮询数据库
        scheduler.scheduleWithFixedDelay(() -> {
            try {
                List<ProviderConfig> currentConfigs = loadConfigs();
                
                if (!configsEqual(lastConfigs, currentConfigs)) {
                    ConfigChangeEvent event = ConfigChangeEvent.builder()
                        .type(ConfigChangeEvent.ChangeType.MODIFIED)
                        .newConfigs(currentConfigs)
                        .oldConfigs(lastConfigs)
                        .timestamp(Instant.now())
                        .build();
                    
                    listener.onConfigChanged(event);
                    lastConfigs = new ArrayList<>(currentConfigs);
                }
            } catch (Exception e) {
                log.error("Failed to check config changes", e);
            }
        }, 10, 10, TimeUnit.SECONDS); // 每10秒检查一次
    }
    
    private boolean configsEqual(List<ProviderConfig> list1, List<ProviderConfig> list2) {
        if (list1.size() != list2.size()) return false;
        // 比较配置内容...
        return true;
    }
    
    @PreDestroy
    public void destroy() {
        scheduler.shutdown();
    }
}
```

### 3. DynamicProviderManager (动态管理器)

```java
@Component
@Slf4j
public class DynamicProviderManager implements ApplicationRunner, ConfigChangeListener {
    
    private final List<ProviderConfigSource> configSources;
    private final ProviderFactory providerFactory;
    private final ProviderRegistry providerRegistry;
    private final AIEngineRegistry engineRegistry;
    
    public DynamicProviderManager(
            List<ProviderConfigSource> configSources,
            ProviderFactory providerFactory,
            ProviderRegistry providerRegistry,
            AIEngineRegistry engineRegistry) {
        this.configSources = configSources;
        this.providerFactory = providerFactory;
        this.providerRegistry = providerRegistry;
        this.engineRegistry = engineRegistry;
    }
    
    @Override
    public void run(ApplicationArguments args) {
        // 应用启动时初始化
        initializeProviders();
        
        // 启动监听
        startWatching();
    }
    
    /**
     * 初始化所有Providers
     */
    private void initializeProviders() {
        log.info("开始初始化Providers...");
        
        for (ProviderConfigSource source : configSources) {
            try {
                List<ProviderConfig> configs = source.loadConfigs();
                log.info("从 {} 加载了 {} 个配置", source.getSourceName(), configs.size());
                
                for (ProviderConfig config : configs) {
                    try {
                        providerFactory.initializeProvider(config);
                    } catch (Exception e) {
                        log.error("初始化Provider失败: {}", config.getId(), e);
                    }
                }
            } catch (Exception e) {
                log.error("从配置源加载失败: {}", source.getSourceName(), e);
            }
        }
        
        log.info("Providers初始化完成，共 {} 个", providerRegistry.count());
    }
    
    /**
     * 启动配置监听
     */
    private void startWatching() {
        for (ProviderConfigSource source : configSources) {
            if (source.supportsWatch()) {
                try {
                    source.watchChanges(this);
                    log.info("已启动配置监听: {}", source.getSourceName());
                } catch (Exception e) {
                    log.error("启动配置监听失败: {}", source.getSourceName(), e);
                }
            }
        }
    }
    
    @Override
    public void onConfigChanged(ConfigChangeEvent event) {
        log.info("检测到配置变化: type={}, timestamp={}", 
            event.getType(), event.getTimestamp());
        
        try {
            handleConfigChange(event);
        } catch (Exception e) {
            log.error("处理配置变化失败", e);
        }
    }
    
    /**
     * 处理配置变化
     */
    private void handleConfigChange(ConfigChangeEvent event) {
        List<ProviderConfig> newConfigs = event.getNewConfigs();
        List<ProviderConfig> oldConfigs = event.getOldConfigs();
        
        // 构建配置映射
        Map<String, ProviderConfig> newMap = newConfigs.stream()
            .collect(Collectors.toMap(ProviderConfig::getId, c -> c));
        Map<String, ProviderConfig> oldMap = oldConfigs != null 
            ? oldConfigs.stream().collect(Collectors.toMap(ProviderConfig::getId, c -> c))
            : Collections.emptyMap();
        
        // 1. 处理删除的配置
        for (String oldId : oldMap.keySet()) {
            if (!newMap.containsKey(oldId)) {
                log.info("移除Provider: {}", oldId);
                providerFactory.removeProvider(oldId);
            }
        }
        
        // 2. 处理新增和修改的配置
        for (Map.Entry<String, ProviderConfig> entry : newMap.entrySet()) {
            String id = entry.getKey();
            ProviderConfig newConfig = entry.getValue();
            ProviderConfig oldConfig = oldMap.get(id);
            
            if (oldConfig == null) {
                // 新增
                log.info("新增Provider: {}", id);
                providerFactory.initializeProvider(newConfig);
            } else if (!configEquals(oldConfig, newConfig)) {
                // 修改
                log.info("更新Provider: {}", id);
                providerFactory.reloadProvider(newConfig);
            }
        }
        
        log.info("配置更新完成");
    }
    
    /**
     * 比较配置是否相同
     */
    private boolean configEquals(ProviderConfig c1, ProviderConfig c2) {
        return Objects.equals(c1.getType(), c2.getType())
            && Objects.equals(c1.getModel(), c2.getModel())
            && Objects.equals(c1.getBaseUrl(), c2.getBaseUrl())
            && Objects.equals(c1.getApiKey(), c2.getApiKey())
            && Objects.equals(c1.getExtra(), c2.getExtra());
    }
    
    /**
     * 手动刷新配置
     */
    public void refresh() {
        log.info("手动触发配置刷新");
        
        List<ProviderConfig> allConfigs = new ArrayList<>();
        for (ProviderConfigSource source : configSources) {
            allConfigs.addAll(source.loadConfigs());
        }
        
        ConfigChangeEvent event = ConfigChangeEvent.builder()
            .type(ConfigChangeEvent.ChangeType.RELOADED)
            .newConfigs(allConfigs)
            .oldConfigs(providerRegistry.getAll())
            .timestamp(Instant.now())
            .build();
        
        onConfigChanged(event);
    }
}
```

### 4. 文件监听服务

```java
/**
 * 文件变化监听服务
 */
@Slf4j
public class FileWatchService {
    
    private final Path filePath;
    private final Runnable onChange;
    private WatchService watchService;
    private Thread watchThread;
    private volatile boolean running = false;
    
    public FileWatchService(Path filePath, Runnable onChange) {
        this.filePath = filePath;
        this.onChange = onChange;
    }
    
    public void start() {
        if (running) {
            return;
        }
        
        try {
            watchService = FileSystems.getDefault().newWatchService();
            Path dir = filePath.getParent();
            dir.register(watchService, 
                StandardWatchEventKinds.ENTRY_MODIFY,
                StandardWatchEventKinds.ENTRY_CREATE);
            
            running = true;
            watchThread = new Thread(this::watch, "FileWatchService");
            watchThread.setDaemon(true);
            watchThread.start();
            
            log.info("开始监听文件变化: {}", filePath);
        } catch (IOException e) {
            log.error("启动文件监听失败", e);
        }
    }
    
    private void watch() {
        while (running) {
            try {
                WatchKey key = watchService.take();
                
                for (WatchEvent<?> event : key.pollEvents()) {
                    Path changed = (Path) event.context();
                    if (filePath.endsWith(changed)) {
                        log.info("检测到文件变化: {}", changed);
                        // 延迟一点，确保文件写入完成
                        Thread.sleep(500);
                        onChange.run();
                    }
                }
                
                key.reset();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } catch (Exception e) {
                log.error("文件监听出错", e);
            }
        }
    }
    
    public void stop() {
        running = false;
        if (watchThread != null) {
            watchThread.interrupt();
        }
        if (watchService != null) {
            try {
                watchService.close();
            } catch (IOException e) {
                log.error("关闭文件监听失败", e);
            }
        }
    }
}
```

## 配置文件示例

### ai-providers.json
```json
{
  "providers": [
    {
      "id": "openai-gpt4",
      "type": "openai",
      "model": "gpt-4",
      "baseUrl": "https://api.openai.com",
      "apiKey": "${OPENAI_API_KEY}",
      "enabled": true,
      "extra": {
        "engineType": "spring-ai"
      }
    },
    {
      "id": "deepseek",
      "type": "openai",
      "model": "deepseek-chat",
      "baseUrl": "https://api.deepseek.com",
      "apiKey": "${DEEPSEEK_API_KEY}",
      "enabled": true,
      "extra": {
        "engineType": "spring-ai"
      }
    }
  ]
}
```

### application.yml
```yaml
lightr:
  ai:
    # 配置源类型: json(默认) 
