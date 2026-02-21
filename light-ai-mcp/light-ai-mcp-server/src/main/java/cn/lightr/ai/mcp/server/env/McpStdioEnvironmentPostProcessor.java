package cn.lightr.ai.mcp.server.env;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

import java.util.HashMap;
import java.util.Map;

/**
 * 当检测到 stdio 传输类型时，自动注入必要的 Spring 配置：
 * <ul>
 *   <li>spring.main.web-application-type=none</li>
 *   <li>spring.main.banner-mode=off</li>
 *   <li>logging.pattern.console=（空，禁止控制台日志污染 stdout）</li>
 * </ul>
 *
 * <p>使用 {@link EnvironmentPostProcessor} 在容器启动前注入，优先级低于用户自定义配置，
 * 即用户仍可在 application.properties 中覆盖这些值。
 *
 * @author Lightr
 */
public class McpStdioEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {

    /**
     * 属性源名称，优先级低于 application.properties，允许用户覆盖
     */
    private static final String PROPERTY_SOURCE_NAME = "mcpStdioDefaults";

    /**
     * 单传输配置 key
     */
    private static final String TRANSPORT_KEY = "lightr.ai.mcp.server.transport";


    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        if (!isStdioEnabled(environment)) {
            return;
        }

        // 已存在同名属性源则跳过（幂等）
        if (environment.getPropertySources().contains(PROPERTY_SOURCE_NAME)) {
            return;
        }

        Map<String, Object> props = new HashMap<>();
        props.put("spring.main.web-application-type", "none");
        props.put("spring.main.banner-mode", "off");
        props.put("logging.pattern.console", "");
        props.put("logging.file.name", "stdiolog.log");

        // 插入到最低优先级（排在 application.properties 之后），允许用户覆盖
        environment.getPropertySources().addLast(
                new MapPropertySource(PROPERTY_SOURCE_NAME, props)
        );
    }

    /**
     * 检测是否配置了 stdio 传输类型
     * 兼容单传输（transport=STDIO）和多传输（transports 包含 STDIO）
     */
    private boolean isStdioEnabled(ConfigurableEnvironment environment) {
        // 检查单传输
        String transport = environment.getProperty(TRANSPORT_KEY, "");
        if ("STDIO".equalsIgnoreCase(transport.trim())) {
            return true;
        }
        return false;
    }

    /**
     * 判断逗号分隔的字符串中是否包含 STDIO
     */
    private boolean containsStdio(String value) {
        if (value == null || value.isEmpty()) {
            return false;
        }
        for (String part : value.split(",")) {
            if ("STDIO".equalsIgnoreCase(part.trim())) {
                return true;
            }
        }
        return false;
    }

    /**
     * 优先级：在标准 ConfigFileApplicationListener 之后执行，确保能读到用户配置；
     * 同时比 AutoConfiguration 早，确保配置在容器启动前生效。
     */
    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }
}
