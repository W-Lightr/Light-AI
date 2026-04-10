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

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;

import java.util.Map;

/**
 * Think tool
 * 当LLM提供想法但不选择任何工具时使用
 *
 * @author Lightr
 */
@Slf4j
public class ThinkTool extends AbstractBaseTool<Map<String, Object>> {

    public static final String name = "think";
    public static final String SERVICE_GROUP = "default";

    private final ObjectMapper objectMapper;

    /**
     * Constructor
     *
     * @param objectMapper Object mapper
     */
    public ThinkTool(ObjectMapper objectMapper) {
        super(name, "Record a thought or reasoning step without taking action", castInputType());
        this.objectMapper = objectMapper;
        setServiceGroup(SERVICE_GROUP);
    }

    @SuppressWarnings("unchecked")
    private static Class<Map<String, Object>> castInputType() {
        return (Class<Map<String, Object>>) (Class<?>) Map.class;
    }

    @Override
    public String getParameters() {
        return """
            {
              "type": "object",
              "properties": {
                "message": {
                  "type": "string",
                  "description": "The thought or reasoning content"
                }
              },
              "required": ["message"]
            }
            """;
    }

    @Override
    public ToolExecuteResult run(Map<String, Object> input) {
        try {
            String message = extractMessage(input);
            log.info("ThinkTool recorded: {}", message);

            Map<String, Object> result = Map.of(
                "thought", message,
                "recorded", true,
                "timestamp", System.currentTimeMillis()
            );

            return new ToolExecuteResult(objectMapper.writeValueAsString(result));

        } catch (Exception e) {
            log.error("Error in ThinkTool", e);
            return ToolExecuteResult.error(e.getMessage());
        }
    }

    /**
     * Extract message from input
     */
    private String extractMessage(Map<String, Object> input) {
        if (input == null) {
            return "No thought provided";
        }

        Object message = input.get("message");
        if (message != null) {
            return message.toString();
        }

        return input.toString();
    }

    @Override
    public ToolStateInfo getCurrentToolStateString() {
        return ToolStateInfo.idle(name, SERVICE_GROUP);
    }

    /**
     * Think input class
     */
    @Data
    public static class ThinkInput {
        private String message;
    }
}
