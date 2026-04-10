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

import java.io.Serializable;

/**
 * Tool state information
 * 表示用于调试和监视的工具的当前状态
 *
 * @author Lightr
 */
@Data
public class ToolStateInfo implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * Tool name
     */
    private String toolName;

    /**
     * Service group
     */
    private String serviceGroup;

    /**
     * Current state
     */
    private String state;

    /**
     * Last action performed
     */
    private String lastAction;

    /**
     * Error message if any
     */
    private String errorMessage;

    /**
     * Timestamp of state
     */
    private long timestamp;

    /**
     * Default constructor
     */
    public ToolStateInfo() {
        this.timestamp = System.currentTimeMillis();
    }

    /**
     * Constructor with basic info
     *
     * @param toolName Tool name
     * @param serviceGroup Service group
     * @param state Current state
     */
    public ToolStateInfo(String toolName, String serviceGroup, String state) {
        this.toolName = toolName;
        this.serviceGroup = serviceGroup;
        this.state = state;
        this.timestamp = System.currentTimeMillis();
    }

    /**
     * Create success state
     */
    public static ToolStateInfo success(String toolName, String serviceGroup) {
        return new ToolStateInfo(toolName, serviceGroup, "SUCCESS");
    }

    /**
     * Create running state
     */
    public static ToolStateInfo running(String toolName, String serviceGroup) {
        return new ToolStateInfo(toolName, serviceGroup, "RUNNING");
    }

    /**
     * Create error state
     */
    public static ToolStateInfo error(String toolName, String serviceGroup, String errorMessage) {
        ToolStateInfo info = new ToolStateInfo(toolName, serviceGroup, "ERROR");
        info.setErrorMessage(errorMessage);
        return info;
    }

    /**
     * Create idle state
     */
    public static ToolStateInfo idle(String toolName, String serviceGroup) {
        return new ToolStateInfo(toolName, serviceGroup, "IDLE");
    }
}
