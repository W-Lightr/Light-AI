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
import org.springframework.ai.tool.ToolCallback;

/**
 * Tool callback context
 * 使用其关联的工具函数实例包装ToolCallback
 *
 * @author Lightr
 */
@Data
public class ToolCallBackContext {

    /**
     * Spring AI ToolCallback
     */
    private ToolCallback toolCallback;

    /**
     * Tool function instance
     */
    private ToolCallBiFunctionDef<?> functionInstance;

    /**
     * Default constructor
     */
    public ToolCallBackContext() {
    }

    /**
     * Constructor with both components
     *
     * @param toolCallback ToolCallback
     * @param functionInstance Tool function instance
     */
    public ToolCallBackContext(ToolCallback toolCallback, ToolCallBiFunctionDef<?> functionInstance) {
        this.toolCallback = toolCallback;
        this.functionInstance = functionInstance;
    }

    /**
     * Create context from components
     *
     * @param toolCallback ToolCallback
     * @param functionInstance Tool function instance
     * @return ToolCallBackContext
     */
    public static ToolCallBackContext of(ToolCallback toolCallback, ToolCallBiFunctionDef<?> functionInstance) {
        return new ToolCallBackContext(toolCallback, functionInstance);
    }

    /**
     * Check if this context has a tool callback
     *
     * @return true if has callback
     */
    public boolean hasToolCallback() {
        return toolCallback != null;
    }

    /**
     * Check if this context has a function instance
     *
     * @return true if has function
     */
    public boolean hasFunctionInstance() {
        return functionInstance != null;
    }
}
