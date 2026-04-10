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
package cn.lightr.ai.agent.tool.builtins;

import cn.lightr.ai.agent.tool.AbstractBaseTool;
import cn.lightr.ai.agent.tool.ToolExecuteResult;
import cn.lightr.ai.agent.tool.ToolStateInfo;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;

/**
 * Bash execute tool (JManus-aligned)
 * Executes shell commands with cross-platform support (Windows/Linux/Mac).
 *
 * @author Lightr
 */
@Slf4j
public class BashExecuteTool extends AbstractBaseTool<BashExecuteTool.BashInput> {

    public static final String NAME = "execute";
    public static final String SERVICE_GROUP = "bash";

    private static final int DEFAULT_TIMEOUT = 60;
    private static final String OS_NAME = System.getProperty("os.name");

    public BashExecuteTool() {
        super(NAME, "Execute a shell command in the terminal.", BashInput.class);
        setServiceGroup(SERVICE_GROUP);
    }

    @Override
    public String getDescription() {
        return String.format("Execute shell commands in the terminal. Current OS: %s. " +
            "Supports all standard shell commands for the current operating system.", OS_NAME);
    }

    @Override
    public String getDescriptionWithServiceGroup() {
        return String.format("[%s] %s", SERVICE_GROUP, getDescription());
    }

    @Override
    public String getParameters() {
        return """
            {
              "type": "object",
              "properties": {
                "command": {
                  "type": "string",
                  "description": "The shell command to execute. Use appropriate syntax for the current OS (cmd.exe for Windows, bash for Linux/Mac)"
                },
                "timeout": {
                  "type": "integer",
                  "description": "Timeout in seconds (default: 60, max: 300)"
                },
                "working_dir": {
                  "type": "string",
                  "description": "Working directory for command execution (optional, defaults to current directory)"
                }
              },
              "required": ["command"]
            }
            """;
    }

    @Override
    public ToolExecuteResult run(BashInput input) {
        String command = input.getCommand();

        if (command == null || command.trim().isEmpty()) {
            return ToolExecuteResult.error("Command cannot be empty");
        }

        int timeout = validateTimeout(input.getTimeout());
        String workingDir = input.getWorkingDir();

        log.info("Executing shell command: {} (timeout: {}s, cwd: {})", command, timeout, workingDir);
        log.info("Current OS: {}", OS_NAME);

        try {
            // Create appropriate shell executor for the OS
            ShellCommandExecutor executor = ShellExecutorFactory.createExecutor();

            // Execute the command
            ShellCommandExecutor.ShellResult result = executor.execute(command, workingDir, timeout);

            // Build response
            if (result.isSuccess()) {
                String output = result.getOutput();
                log.info("Command executed successfully (exit code: 0, output length: {})", output.length());
                return new ToolExecuteResult(output);
            } else if (result.isTimedOut()) {
                log.warn("Command timed out after {} seconds: {}", timeout, command);
                return ToolExecuteResult.error("Command timed out after " + timeout + " seconds. " +
                    "Partial output: " + result.getStdout());
            } else {
                log.warn("Command failed with exit code {}: {}", result.getExitCode(), command);
                return ToolExecuteResult.error(String.format(
                    "Command exited with code %d:\n%s",
                    result.getExitCode(),
                    result.getOutput()
                ));
            }

        } catch (Exception e) {
            log.error("Error executing command: {}", command, e);
            return ToolExecuteResult.error("Error executing command: " + e.getMessage());
        }
    }

    /**
     * Validate and normalize timeout value
     */
    private int validateTimeout(Integer timeout) {
        if (timeout == null || timeout <= 0) {
            return DEFAULT_TIMEOUT;
        }
        // Cap at 300 seconds (5 minutes)
        return Math.min(timeout, 300);
    }

    @Override
    public ToolStateInfo getCurrentToolStateString() {
        String stateInfo = String.format("""
            Shell Tool State:
            - OS: %s
            - Service Group: %s
            """, OS_NAME, SERVICE_GROUP);
        return new ToolStateInfo(NAME, SERVICE_GROUP, stateInfo);
    }

    @Override
    public void cleanup(String planId) {
        log.debug("BashExecuteTool cleanup for planId: {}", planId);
    }

    /**
     * Input class for Bash tool
     */
    @Data
    public static class BashInput {
        /**
         * The shell command to execute
         */
        private String command;

        /**
         * Timeout in seconds (default: 60, max: 300)
         */
        private Integer timeout;

        /**
         * Working directory for command execution
         */
        private String workingDir;
    }
}