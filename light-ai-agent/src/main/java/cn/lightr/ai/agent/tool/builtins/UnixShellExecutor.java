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

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.util.concurrent.*;

/**
 * Unix (Linux/Mac) command executor implementation.
 *
 * @author Lightr
 */
public class UnixShellExecutor implements ShellCommandExecutor {

    private static final Logger log = LoggerFactory.getLogger(UnixShellExecutor.class);

    private Process currentProcess;
    private volatile boolean terminated = false;

    @Override
    public ShellResult execute(String command, String workingDir, int timeoutSeconds) {
        log.info("Executing Unix command: {}", command);

        try {
            ProcessBuilder pb = new ProcessBuilder("/bin/bash", "-c", command);

            if (workingDir != null && !workingDir.isEmpty()) {
                pb.directory(new File(workingDir));
            }

            // Set Unix environment variables
            pb.environment().put("LANG", "en_US.UTF-8");
            pb.environment().put("SHELL", "/bin/bash");
            // Disable pagers to ensure direct output
            pb.environment().put("PAGER", "cat");
            pb.environment().put("GIT_PAGER", "cat");
            pb.environment().put("MANPAGER", "cat");

            currentProcess = pb.start();
            terminated = false;

            // Use ExecutorService to read stdout and stderr concurrently
            ExecutorService executor = Executors.newFixedThreadPool(2);
            StringBuilder stdoutBuilder = new StringBuilder();
            StringBuilder stderrBuilder = new StringBuilder();

            try {
                // Read stdout in separate thread
                Future<String> stdoutFuture = executor.submit(() -> {
                    StringBuilder builder = new StringBuilder();
                    try (BufferedReader reader = new BufferedReader(
                            new InputStreamReader(currentProcess.getInputStream(), "UTF-8"))) {
                        String line;
                        while ((line = reader.readLine()) != null) {
                            log.debug("[stdout] {}", line);
                            builder.append(line).append("\n");
                        }
                    } catch (Exception e) {
                        log.error("Error reading stdout", e);
                    }
                    return builder.toString();
                });

                // Read stderr in separate thread
                Future<String> stderrFuture = executor.submit(() -> {
                    StringBuilder builder = new StringBuilder();
                    try (BufferedReader reader = new BufferedReader(
                            new InputStreamReader(currentProcess.getErrorStream(), "UTF-8"))) {
                        String line;
                        while ((line = reader.readLine()) != null) {
                            log.debug("[stderr] {}", line);
                            builder.append(line).append("\n");
                        }
                    } catch (Exception e) {
                        log.error("Error reading stderr", e);
                    }
                    return builder.toString();
                });

                // Wait for process to complete with timeout
                boolean completed = currentProcess.waitFor(timeoutSeconds, TimeUnit.SECONDS);

                if (!completed) {
                    log.warn("Command timed out after {} seconds", timeoutSeconds);
                    terminate();
                    // Get any output that was collected before timeout
                    stdoutBuilder.append(stdoutFuture.get(1, TimeUnit.SECONDS));
                    stderrBuilder.append(stderrFuture.get(1, TimeUnit.SECONDS));
                    return new ShellResult(-1, stdoutBuilder.toString(), stderrBuilder.toString(), true);
                }

                // Wait for output reading to complete
                try {
                    stdoutBuilder.append(stdoutFuture.get(5, TimeUnit.SECONDS));
                    stderrBuilder.append(stderrFuture.get(5, TimeUnit.SECONDS));
                } catch (TimeoutException e) {
                    log.warn("Timeout waiting for output readers");
                }

                int exitCode = currentProcess.exitValue();
                log.info("Command completed with exit code: {}", exitCode);

                return new ShellResult(exitCode, stdoutBuilder.toString(), stderrBuilder.toString(), false);

            } finally {
                executor.shutdownNow();
            }

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.error("Command execution interrupted", e);
            return new ShellResult(-1, "", "Execution interrupted: " + e.getMessage(), false);
        } catch (Exception e) {
            log.error("Error executing Unix command", e);
            return new ShellResult(-1, "", "Error: " + e.getMessage(), false);
        }
    }

    @Override
    public void terminate() {
        if (currentProcess != null && currentProcess.isAlive()) {
            terminated = true;
            // First try SIGINT (ctrl+c)
            currentProcess.destroy();
            try {
                if (!currentProcess.waitFor(3, TimeUnit.SECONDS)) {
                    // Force terminate if process doesn't respond
                    currentProcess.destroyForcibly();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                currentProcess.destroyForcibly();
            }
            log.info("Unix process terminated");
        }
    }
}