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
package cn.lightr.ai.agent.recorder.entity;

import lombok.Data;

/**
 * Act工具信息
 * 记录有关在操作执行阶段使用的工具的详细信息
 *
 * @author Lightr
 */
@Data
public class ActToolInfo {

    /**
     * Tool name
     */
    private String name;

    /**
     * Tool parameters (serialized JSON)
     */
    private String parameters;

    /**
     * Result of tool execution
     */
    private String result;

    /**
     * Unique identifier for the tool call
     */
    private String toolCallId;

    /**
     * Service group
     */
    private String serviceGroup;

    /**
     * Execution start time
     */
    private Long startTime;

    /**
     * Execution end time
     */
    private Long endTime;

    /**
     * Default constructor
     */
    public ActToolInfo() {
    }

    /**
     * Constructor with required fields
     *
     * @param name Tool name
     * @param parameters Tool parameters
     * @param toolCallId Tool call ID
     */
    public ActToolInfo(String name, String parameters, String toolCallId) {
        this.name = name;
        this.parameters = parameters;
        this.toolCallId = toolCallId;
    }

    /**
     * Constructor with all fields
     *
     * @param name Tool name
     * @param parameters Tool parameters
     * @param result Tool execution result
     * @param toolCallId Tool call ID
     */
    public ActToolInfo(String name, String parameters, String result, String toolCallId) {
        this.name = name;
        this.parameters = parameters;
        this.result = result;
        this.toolCallId = toolCallId;
    }

    /**
     * Get execution duration in milliseconds
     *
     * @return Duration or null if times not set
     */
    public Long getDuration() {
        if (startTime != null && endTime != null) {
            return endTime - startTime;
        }
        return null;
    }

    @Override
    public String toString() {
        return "ActToolInfo{" +
            "name='" + name + '\'' +
            ", toolCallId='" + toolCallId + '\'' +
            ", hasResult=" + (result != null && !result.isEmpty()) +
            '}';
    }
}
