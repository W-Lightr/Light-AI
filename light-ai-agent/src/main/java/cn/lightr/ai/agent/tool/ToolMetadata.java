/*
 * Copyright 2025 the original author or authors.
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
package cn.lightr.ai.agent.tool;

import lombok.Data;

/**
 * Tool metadata for registry
 * Describes a tool's basic information for user selection
 *
 * @author Lightr
 */
@Data
public class ToolMetadata {

    /**
     * Tool unique key (qualified name: serviceGroup-toolName)
     */
    private String key;

    /**
     * Tool name
     */
    private String name;

    /**
     * Tool description
     */
    private String description;

    /**
     * Service group (for grouping tools)
     */
    private String serviceGroup;

    /**
     * Tool source type
     */
    private ToolSource source;

    /**
     * Input type class name
     */
    private String inputType;

    /**
     * Tool source enum
     */
    public enum ToolSource {
        /** Built-in tool (part of light-ai-agent) */
        BUILTIN,
        /** External implementation (custom ToolCallBiFunctionDef bean) */
        EXTERNAL,
        /** MCP tool (from MCP server) */
        MCP
    }

    public ToolMetadata() {
    }

    public ToolMetadata(String key, String name, String description,
                        String serviceGroup, ToolSource source, String inputType) {
        this.key = key;
        this.name = name;
        this.description = description;
        this.serviceGroup = serviceGroup;
        this.source = source;
        this.inputType = inputType;
    }

    /**
     * Create from ToolCallBiFunctionDef
     */
    public static ToolMetadata fromToolDef(ToolCallBiFunctionDef<?> toolDef, ToolSource source) {
        String serviceGroup = toolDef.getServiceGroup();
        String name = toolDef.getName();
        String key = buildKey(serviceGroup, name);

        return new ToolMetadata(
            key,
            name,
            toolDef.getDescription(),
            serviceGroup,
            source,
            toolDef.getInputType() != null ? toolDef.getInputType().getSimpleName() : null
        );
    }

    /**
     * Build qualified key
     */
    public static String buildKey(String serviceGroup, String name) {
        if (serviceGroup != null && !serviceGroup.isEmpty() && !"default".equals(serviceGroup)) {
            return serviceGroup + "-" + name;
        }
        return name;
    }
}