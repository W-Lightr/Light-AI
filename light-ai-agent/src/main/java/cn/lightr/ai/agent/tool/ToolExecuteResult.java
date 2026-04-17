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
 * Tool execution result (JManus-aligned)
 * Represents the result of a tool execution
 *
 * @author Lightr
 */
@Data
public class ToolExecuteResult implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * Output content from tool execution
     */
    private String output;

    /**
     * Whether the execution was interrupted
     */
    private boolean interrupted;

    /**
     * Default constructor
     */
    public ToolExecuteResult() {
    }

    /**
     * Constructor with output
     *
     * @param output Output content
     */
    public ToolExecuteResult(String output) {
        this.output = output;
        this.interrupted = false;
    }

    /**
     * Constructor with output and interrupted flag
     *
     * @param output Output content
     * @param interrupted Whether execution was interrupted
     */
    public ToolExecuteResult(String output, boolean interrupted) {
        this.output = output;
        this.interrupted = interrupted;
    }

    /**
     * Create success result
     *
     * @param output Output content
     * @return Success result
     */
    public static ToolExecuteResult success(String output) {
        return new ToolExecuteResult(output, false);
    }

    /**
     * Create interrupted result
     *
     * @param output Output content
     * @return Interrupted result
     */
    public static ToolExecuteResult interrupted(String output) {
        return new ToolExecuteResult(output, true);
    }

    /**
     * Create error result
     *
     * @param errorMessage Error message
     * @return Error result
     */
    public static ToolExecuteResult error(String errorMessage) {
        return new ToolExecuteResult("{\"error\": \"" + escapeJson(errorMessage) + "\"}", false);
    }

    /**
     * Check if execution was successful (not interrupted and output doesn't contain error)
     *
     * @return true if successful
     */
    public boolean isSuccess() {
        if (interrupted) {
            return false;
        }
        // Check if output indicates an error
        if (output != null && output.contains("{\"error\":")) {
            return false;
        }
        return true;
    }

    /**
     * Escape JSON string
     */
    private static String escapeJson(String str) {
        if (str == null) return "";
        return str.replace("\\", "\\\\")
                  .replace("\"", "\\\"")
                  .replace("\n", "\\n")
                  .replace("\r", "\\r")
                  .replace("\t", "\\t");
    }
}