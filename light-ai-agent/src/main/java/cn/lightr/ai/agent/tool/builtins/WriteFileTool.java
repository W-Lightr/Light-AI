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
import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;

/**
 * Write file tool (JManus-aligned)
 * Writes content to a file with support for creating directories and encoding.
 *
 * @author Lightr
 */
@Slf4j
public class WriteFileTool extends AbstractBaseTool<WriteFileTool.WriteFileInput> {

    public static final String NAME = "write_file";
    public static final String SERVICE_GROUP = "fs";

    public WriteFileTool() {
        super(NAME, "Write content to a file.", WriteFileInput.class);
        setServiceGroup(SERVICE_GROUP);
    }

    @Override
    public String getDescription() {
        return "Write content to a file. Creates parent directories if they don't exist. " +
            "Can optionally append to existing file instead of overwriting.";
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
                "file_path": {
                  "type": "string",
                  "description": "The absolute path to the file to write"
                },
                "content": {
                  "type": "string",
                  "description": "The content to write to the file"
                },
                "mode": {
                  "type": "string",
                  "enum": ["write", "append"],
                  "description": "Write mode: 'write' to overwrite (default), 'append' to add to existing content"
                },
                "encoding": {
                  "type": "string",
                  "description": "Optional file encoding (default: UTF-8)"
                },
                "create_dirs": {
                  "type": "boolean",
                  "description": "Whether to create parent directories if they don't exist (default: true)"
                }
              },
              "required": ["file_path", "content"]
            }
            """;
    }

    @Override
    public ToolExecuteResult run(WriteFileInput input) {
        String filePath = input.getFilePath();
        String content = input.getContent();

        if (filePath == null || filePath.trim().isEmpty()) {
            return ToolExecuteResult.error("File path cannot be empty");
        }

        if (content == null) {
            content = "";
        }

        Path path = Paths.get(filePath);

        // Determine write mode
        boolean append = "append".equalsIgnoreCase(input.getMode());
        boolean createDirs = input.getCreateDirs() == null || input.getCreateDirs();

        // Determine encoding
        Charset charset = getCharset(input.getEncoding());

        log.info("Writing to file: {} (mode: {}, encoding: {}, content length: {})",
            filePath, append ? "append" : "write", charset.name(), content.length());

        try {
            // Create parent directories if needed
            if (createDirs) {
                Path parentDir = path.getParent();
                if (parentDir != null && !Files.exists(parentDir)) {
                    Files.createDirectories(parentDir);
                    log.info("Created parent directories: {}", parentDir);
                }
            }

            // Check if file exists
            boolean fileExisted = Files.exists(path);

            // Write content
            if (append && fileExisted) {
                // Append with newline for readability
                String existingContent = Files.readString(path, charset);
                if (!existingContent.isEmpty() && !existingContent.endsWith("\n")) {
                    content = "\n" + content;
                }
                Files.writeString(path, content, charset, StandardOpenOption.APPEND);
            } else {
                Files.writeString(path, content, charset,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.TRUNCATE_EXISTING,
                    StandardOpenOption.WRITE);
            }

            // Verify write
            long bytesWritten = Files.size(path);
            int lineCount = content.split("\n").length;

            String result = String.format(
                "✅ SUCCESS: Wrote %d bytes (%d lines) to file: %s\n" +
                "Mode: %s, Encoding: %s\n\n" +
                "The file has been written successfully. The task is complete.\n" +
                "You should now call the 'terminate' tool to finish.",
                content.length(), lineCount, filePath,
                append ? "append" : "overwrite",
                charset.name()
            );

            log.info("File written successfully: {} bytes, {} lines", bytesWritten, lineCount);
            return new ToolExecuteResult(result);

        } catch (IOException e) {
            log.error("Error writing to file: {}", filePath, e);
            return ToolExecuteResult.error("Error writing to file: " + e.getMessage());
        } catch (SecurityException e) {
            log.error("Security exception writing to file: {}", filePath, e);
            return ToolExecuteResult.error("Permission denied: " + e.getMessage());
        }
    }

    /**
     * Get charset from encoding name
     */
    private Charset getCharset(String encoding) {
        if (encoding == null || encoding.isEmpty()) {
            return StandardCharsets.UTF_8;
        }

        try {
            return Charset.forName(encoding);
        } catch (Exception e) {
            log.warn("Unknown encoding: {}, using UTF-8", encoding);
            return StandardCharsets.UTF_8;
        }
    }

    @Override
    public ToolStateInfo getCurrentToolStateString() {
        return new ToolStateInfo(NAME, SERVICE_GROUP, "File write tool ready");
    }

    @Override
    public void cleanup(String planId) {
        log.debug("WriteFileTool cleanup for planId: {}", planId);
    }

    /**
     * Input class for WriteFile tool
     */
    @Data
    public static class WriteFileInput {
        /**
         * The absolute path to the file to write
         */
        @JsonProperty("file_path")
        @JsonAlias("filePath")
        private String filePath;

        /**
         * The content to write to the file
         */
        private String content;

        /**
         * Write mode: "write" (overwrite) or "append"
         */
        private String mode;

        /**
         * Optional file encoding
         */
        private String encoding;

        /**
         * Whether to create parent directories if they don't exist
         */
        @JsonProperty("create_dirs")
        @JsonAlias("createDirs")
        private Boolean createDirs;
    }
}