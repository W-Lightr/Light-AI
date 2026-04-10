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
 * Terminate tool (JManus-aligned)
 * Used to terminate agent execution with a message
 *
 * @author Lightr
 */
@Slf4j
public class TerminateTool extends AbstractBaseTool<Object> implements TerminableTool {

    public static final String name = "terminate";
    public static final String SERVICE_GROUP = "default";

    private final String currentPlanId;
    private final String outputKey;
    private final ObjectMapper objectMapper;

    /**
     * Constructor
     *
     * @param currentPlanId Current plan ID
     * @param outputKey Output key
     * @param objectMapper Object mapper
     */
    public TerminateTool(String currentPlanId, String outputKey, ObjectMapper objectMapper) {
        super(name, "Terminate the current agent execution and provide a final message", Object.class);
        this.currentPlanId = currentPlanId;
        this.outputKey = outputKey;
        this.objectMapper = objectMapper;
        setServiceGroup(SERVICE_GROUP);
    }

    @Override
    public String getParameters() {
        return """
            {
              "type": "object",
              "properties": {
                "message": {
                  "type": "string",
                  "description": "Final message or summary of what was accomplished"
                }
              },
              "required": ["message"]
            }
            """;
    }

    @Override
    public boolean isReturnDirect() {
        return true;
    }

    @Override
    public ToolExecuteResult run(Object input) {
        try {
            String message = extractMessage(input);
            log.info("TerminateTool called with message: {}", message);

            Map<String, Object> result = Map.of(
                "terminated", true,
                "message", message,
                "planId", currentPlanId != null ? currentPlanId : "unknown"
            );

            return new ToolExecuteResult(objectMapper.writeValueAsString(result));

        } catch (Exception e) {
            log.error("Error in TerminateTool", e);
            return ToolExecuteResult.error(e.getMessage());
        }
    }

    /**
     * Extract message from input
     */
    private String extractMessage(Object input) {
        if (input == null) {
            return "No message provided";
        }

        if (input instanceof String) {
            return (String) input;
        }

        if (input instanceof Map) {
            Map<?, ?> map = (Map<?, ?>) input;
            Object message = map.get("message");
            if (message != null) {
                return message.toString();
            }
        }

        try {
            return objectMapper.writeValueAsString(input);
        } catch (Exception e) {
            return input.toString();
        }
    }

    @Override
    public ToolStateInfo getCurrentToolStateString() {
        return ToolStateInfo.idle(name, SERVICE_GROUP);
    }

    @Override
    public void cleanup(String planId) {
        log.debug("TerminateTool cleanup for planId: {}", planId);
    }

    /**
     * Terminate input class
     */
    @Data
    public static class TerminateInput {
        private String message;
    }
}