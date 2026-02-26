package cn.lightr.ai.mcp.server.config;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import io.modelcontextprotocol.spec.McpSchema;
import org.springframework.ai.util.JacksonUtils;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;

/**
 * MCP Server ObjectMapper 自动配置
 * 提供专门用于 MCP 协议的 JSON 序列化/反序列化配置
 *
 * <p>配置特性：
 * <ul>
 *   <li>宽松的反序列化：忽略未知属性</li>
 *   <li>空 Bean 处理：不会在序列化空对象时失败</li>
 *   <li>Null 值排除：JSON 输出中不包含 null 值</li>
 *   <li>标准模块：支持 Java 8、JSR-310、Kotlin 等</li>
 * </ul>
 *
 * @author Lightr
 */
@AutoConfiguration
@ConditionalOnClass(McpSchema.class)
@ConditionalOnProperty(prefix = "lightr.ai.mcp.server", name = "enabled", havingValue = "true", matchIfMissing = true)
@ConditionalOnMissingBean(name = "mcpServerObjectMapper")
public class McpServerObjectMapperAutoConfiguration {

    /**
     * 创建用于 MCP 服务器的 ObjectMapper
     *
     * <p>注意：defaultCandidate=false 防止此 MCP 专用 mapper 被注入到
     * 未显式通过名称限定注入点的代码中。
     *
     * @return 配置好的 ObjectMapper 实例
     */
    @Bean(name = "mcpServerObjectMapper", defaultCandidate = false)
    public ObjectMapper mcpServerObjectMapper() {
        return JsonMapper.builder()
                // 反序列化配置
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .enable(DeserializationFeature.ACCEPT_EMPTY_STRING_AS_NULL_OBJECT)
                // 序列化配置
                .disable(SerializationFeature.FAIL_ON_EMPTY_BEANS)
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .serializationInclusion(JsonInclude.Include.NON_NULL)
                // 注册标准 Jackson 模块（Jdk8, JavaTime, ParameterNames, Kotlin）
                .addModules(JacksonUtils.instantiateAvailableModules())
                .build();
    }
}
