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

import java.util.HashMap;
import java.util.Map;

/**
 * System error report tool (JManus-aligned)
 * Used to report system-level errors during agent execution
 *
 * @author Lightr
 */
@Slf4j
public class SystemErrorReportTool extends AbstractBaseTool<Map<String, Object>> {

    public static final String name = "system_error_report";
    public static final String SERVICE_GROUP = "system";

    private final String currentPlanId;
    private final ObjectMapper objectMapper;

    /**
     * Constructor
     *
     * @param currentPlanId Current plan ID
     * @param objectMapper Object mapper
     */
    public SystemErrorReportTool(String currentPlanId, ObjectMapper objectMapper) {
        super(name, "Report a system-level error that occurred during execution", castInputType());
        this.currentPlanId = currentPlanId;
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
                "errorMessage": {
                  "type": "string",
                  "description": "The error message describing what went wrong"
                },
                "functionName": {
                  "type": "string",
                  "description": "The name of the function where the error occurred"
                },
                "stepNumber": {
                  "type": "integer",
                  "description": "The step number where the error occurred"
                },
                "agentName": {
                  "type": "string",
                  "description": "The name of the agent where the error occurred"
                }
              },
              "required": ["errorMessage"]
            }
            """;
    }

    @Override
    public ToolExecuteResult run(Map<String, Object> input) {
        try {
            String errorMessage = (String) input.getOrDefault("errorMessage", "Unknown error");
            String functionName = (String) input.getOrDefault("functionName", "unknown");
            Integer stepNumber = (Integer) input.getOrDefault("stepNumber", 0);
            String agentName = (String) input.getOrDefault("agentName", "unknown");

            log.error("SystemErrorReportTool: {} at step {} in {} ({})",
                errorMessage, stepNumber, functionName, agentName);

            Map<String, Object> result = new HashMap<>();
            result.put("success", false);
            result.put("errorMessage", errorMessage);
            result.put("functionName", functionName);
            result.put("stepNumber", stepNumber);
            result.put("agentName", agentName);
            result.put("planId", currentPlanId != null ? currentPlanId : "unknown");
            result.put("timestamp", System.currentTimeMillis());

            return new ToolExecuteResult(objectMapper.writeValueAsString(result));

        } catch (Exception e) {
            log.error("Error in SystemErrorReportTool", e);
            return ToolExecuteResult.error("Failed to report error: " + e.getMessage());
        }
    }

    @Override
    public ToolStateInfo getCurrentToolStateString() {
        return ToolStateInfo.idle(name, SERVICE_GROUP);
    }

    /**
     * Error input class
     */
    @Data
    public static class ErrorInput {
        private String errorMessage;
        private String functionName;
        private Integer stepNumber;
        private String agentName;
    }
}