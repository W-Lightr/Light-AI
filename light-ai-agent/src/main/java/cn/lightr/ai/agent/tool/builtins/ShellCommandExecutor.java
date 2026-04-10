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

import java.util.List;

/**
 * Shell command executor interface.
 * Provides cross-platform (Windows/Linux/Mac) shell command execution capability.
 *
 * @author Lightr
 */
public interface ShellCommandExecutor {

    /**
     * Execute shell command
     *
     * @param command Command to execute
     * @param workingDir Working directory
     * @param timeoutSeconds Timeout in seconds
     * @return Execution result
     */
    ShellResult execute(String command, String workingDir, int timeoutSeconds);

    /**
     * Terminate the currently executing process
     */
    void terminate();

    /**
     * Get the current system type
     * @return System type (windows/linux/mac)
     */
    default String getOsType() {
        String os = System.getProperty("os.name").toLowerCase();
        if (os.contains("win")) {
            return "windows";
        } else if (os.contains("mac")) {
            return "mac";
        } else {
            return "linux";
        }
    }

    /**
     * Shell execution result
     */
    class ShellResult {
        private final int exitCode;
        private final String stdout;
        private final String stderr;
        private final boolean timedOut;

        public ShellResult(int exitCode, String stdout, String stderr, boolean timedOut) {
            this.exitCode = exitCode;
            this.stdout = stdout != null ? stdout : "";
            this.stderr = stderr != null ? stderr : "";
            this.timedOut = timedOut;
        }

        public int getExitCode() {
            return exitCode;
        }

        public String getStdout() {
            return stdout;
        }

        public String getStderr() {
            return stderr;
        }

        public boolean isTimedOut() {
            return timedOut;
        }

        public boolean isSuccess() {
            return exitCode == 0 && !timedOut;
        }

        public String getOutput() {
            if (stdout.isEmpty() && stderr.isEmpty()) {
                return "Command executed successfully with no output.";
            }
            if (stderr.isEmpty()) {
                return stdout;
            }
            if (stdout.isEmpty()) {
                return "Error: " + stderr;
            }
            return stdout + "\n" + stderr;
        }
    }
}