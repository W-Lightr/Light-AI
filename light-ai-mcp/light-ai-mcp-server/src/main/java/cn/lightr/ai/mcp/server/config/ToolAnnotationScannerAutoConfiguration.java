/*
 * Copyright 2025-2025 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package cn.lightr.ai.mcp.server.config;

import cn.lightr.ai.mcp.server.properties.McpServerProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * @Tool 注解扫描自动配置
 *
 * <p>自动扫描 Spring 容器中所有 Bean 的方法，查找标注了 {@link Tool} 注解的方法，
 * 并将其转换为 {@link ToolCallbackProvider}，供 MCP Server 使用。
 *
 * <p>扫描机制：
 * <ul>
 *   <li>使用 {@link BeanPostProcessor} 在 Bean 初始化后检查其方法</li>
 *   <li>如果发现 @Tool 注解的方法，使用 {@link MethodToolCallbackProvider} 包装该 Bean</li>
 *   <li>生成的 ToolCallbackProvider 会被 {@link ToolCallbackConverterAutoConfiguration} 自动聚合</li>
 * </ul>
 *
 * <p>激活条件：
 * <ul>
 *   <li>classpath 中存在 {@link Tool} 注解类</li>
 *   <li>{@code lightr.ai.mcp.server.tool-annotation-scanner.enabled=true}（默认启用）</li>
 * </ul>
 *
 * @author Lightr
 * @see Tool
 * @see ToolCallbackProvider
 * @see MethodToolCallbackProvider
 */
@AutoConfiguration
@ConditionalOnClass(Tool.class)
@ConditionalOnProperty(prefix = McpServerProperties.CONFIG_PREFIX + ".tool-annotation-scanner",
        name = "enabled", havingValue = "true", matchIfMissing = true)
public class ToolAnnotationScannerAutoConfiguration {

    private static final Logger logger = LoggerFactory.getLogger(ToolAnnotationScannerAutoConfiguration.class);

    /**
     * 注册 @Tool 注解扫描的 BeanPostProcessor
     */
    @Bean
    public static ToolAnnotationBeanPostProcessor toolAnnotationBeanPostProcessor() {
        return new ToolAnnotationBeanPostProcessor();
    }

    /**
     * BeanPostProcessor 实现，扫描 Bean 中的 @Tool 注解方法
     */
    static class ToolAnnotationBeanPostProcessor implements BeanPostProcessor {

        private final List<ToolCallbackProvider> toolCallbackProviders = new ArrayList<>();

        @Override
        public Object postProcessAfterInitialization(Object bean, String beanName) throws BeansException {
            Class<?> beanClass = bean.getClass();

            // 跳过 Spring 内部类和代理类
            if (beanClass.getName().startsWith("org.springframework.")
                    || beanClass.getName().contains("$$")) {
                return bean;
            }

            // 检查 Bean 的方法是否有 @Tool 注解
            boolean hasToolAnnotation = false;
            Method[] methods = beanClass.getDeclaredMethods();

            for (Method method : methods) {
                if (method.isAnnotationPresent(Tool.class)) {
                    hasToolAnnotation = true;
                    break;
                }
            }

            // 如果有 @Tool 注解，创建 ToolCallbackProvider
            if (hasToolAnnotation) {
                try {
                    ToolCallbackProvider provider = MethodToolCallbackProvider.builder()
                            .toolObjects(bean)
                            .build();

                    toolCallbackProviders.add(provider);

                    logger.debug("Registered ToolCallbackProvider for bean '{}' with {} @Tool methods",
                            beanName, provider.getToolCallbacks().length);

                } catch (Exception e) {
                    logger.warn("Failed to create ToolCallbackProvider for bean '{}': {}",
                            beanName, e.getMessage());
                }
            }

            return bean;
        }

        /**
         * 获取所有扫描到的 ToolCallbackProvider
         */
        public List<ToolCallbackProvider> getToolCallbackProviders() {
            return toolCallbackProviders;
        }
    }

    /**
     * 将扫描到的 ToolCallbackProvider 注册为 Bean
     *
     * <p>这个 Bean 会被 {@link ToolCallbackConverterAutoConfiguration} 自动注入并聚合
     */
    @Bean
    public List<ToolCallbackProvider> toolAnnotationProviders(ToolAnnotationBeanPostProcessor processor) {
        List<ToolCallbackProvider> providers = processor.getToolCallbackProviders();

        if (!providers.isEmpty()) {
            logger.debug("Registered {} ToolCallbackProvider(s) from @Tool annotations", providers.size());
        }

        return providers;
    }
}
