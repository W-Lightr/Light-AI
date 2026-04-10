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
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Read file tool (JManus-aligned)
 * Reads file content with support for large files and encoding detection.
 *
 * @author Lightr
 */
@Slf4j
public class ReadFileTool extends AbstractBaseTool<ReadFileTool.ReadFileInput> {

    public static final String NAME = "read_file";
    public static final String SERVICE_GROUP = "fs";

    private static final int DEFAULT_LINE_LIMIT = 2000;

    public ReadFileTool() {
        super(NAME, "Read content from a file.", ReadFileInput.class);
        setServiceGroup(SERVICE_GROUP);
    }

    @Override
    public String getDescription() {
        return "Read and return the content of a file. Supports text files with various encodings. " +
            "For large files, you can specify line range to read.";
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
                  "description": "The absolute path to the file to read"
                },
                "start_line": {
                  "type": "integer",
                  "description": "Optional starting line number (1-based, default: 1)"
                },
                "end_line": {
                  "type": "integer",
                  "description": "Optional ending line number (1-based, default: last line)"
                },
                "encoding": {
                  "type": "string",
                  "description": "Optional file encoding (default: UTF-8)"
                }
              },
              "required": ["file_path"]
            }
            """;
    }

    @Override
    public ToolExecuteResult run(ReadFileInput input) {
        String filePath = input.getFilePath();

        if (filePath == null || filePath.trim().isEmpty()) {
            return ToolExecuteResult.error("File path cannot be empty");
        }

        Path path = Paths.get(filePath);

        // Check if file exists
        if (!Files.exists(path)) {
            log.warn("File not found: {}", filePath);
            return ToolExecuteResult.error("File not found: " + filePath);
        }

        // Check if it's a file (not a directory)
        if (!Files.isRegularFile(path)) {
            log.warn("Path is not a regular file: {}", filePath);
            return ToolExecuteResult.error("Path is not a regular file: " + filePath);
        }

        // Check file size
        try {
            long fileSize = Files.size(path);
            long maxSize = 10 * 1024 * 1024; // 10MB limit
            if (fileSize > maxSize) {
                log.warn("File too large: {} bytes (max: {} bytes)", fileSize, maxSize);
                return ToolExecuteResult.error(
                    String.format("File too large: %d bytes. Maximum supported size is 10MB. " +
                        "Use start_line and end_line to read specific sections.", fileSize));
            }
        } catch (IOException e) {
            log.error("Error checking file size: {}", filePath, e);
            return ToolExecuteResult.error("Error checking file size: " + e.getMessage());
        }

        // Determine encoding
        Charset charset = getCharset(input.getEncoding());

        log.info("Reading file: {} (encoding: {})", filePath, charset.name());

        try {
            // Read with line range if specified
            Integer startLine = input.getStartLine();
            Integer endLine = input.getEndLine();

            if (startLine != null || endLine != null) {
                return readWithLineRange(path, charset, startLine, endLine);
            } else {
                return readFullFile(path, charset);
            }

        } catch (IOException e) {
            log.error("Error reading file: {}", filePath, e);
            return ToolExecuteResult.error("Error reading file: " + e.getMessage());
        }
    }

    /**
     * Read full file content
     */
    private ToolExecuteResult readFullFile(Path path, Charset charset) throws IOException {
        String content = Files.readString(path, charset);
        int lineCount = content.split("\n").length;

        log.info("File read successfully: {} lines, {} characters", lineCount, content.length());

        // Truncate if too long
        if (content.length() > 50000) {
            String truncated = content.substring(0, 50000);
            return new ToolExecuteResult(
                String.format("File content (truncated to first 50000 chars, total: %d chars):\n\n%s",
                    content.length(), truncated));
        }

        return new ToolExecuteResult(content);
    }

    /**
     * Read file with line range
     */
    private ToolExecuteResult readWithLineRange(Path path, Charset charset,
                                                 Integer startLine, Integer endLine) throws IOException {
        int start = startLine != null ? Math.max(1, startLine) : 1;
        int end = endLine != null ? endLine : Integer.MAX_VALUE;

        try (Stream<String> lines = Files.lines(path, charset)) {
            List<String> selectedLines = lines
                .skip(start - 1)
                .limit((long) end - start + 1)
                .collect(Collectors.toList());

            StringBuilder result = new StringBuilder();
            result.append(String.format("File: %s (lines %d-%d)\n\n", path, start, start + selectedLines.size() - 1));

            for (int i = 0; i < selectedLines.size(); i++) {
                result.append(String.format("%6d | %s\n", start + i, selectedLines.get(i)));
            }

            log.info("File read successfully: lines {}-{}", start, start + selectedLines.size() - 1);
            return new ToolExecuteResult(result.toString());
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
        return new ToolStateInfo(NAME, SERVICE_GROUP, "File read tool ready");
    }

    @Override
    public void cleanup(String planId) {
        log.debug("ReadFileTool cleanup for planId: {}", planId);
    }

    /**
     * Input class for ReadFile tool
     */
    @Data
    public static class ReadFileInput {
        /**
         * The absolute path to the file to read
         */
        @JsonProperty("file_path")
        @JsonAlias("filePath")
        private String filePath;

        /**
         * Optional starting line number (1-based)
         */
        @JsonProperty("start_line")
        @JsonAlias("startLine")
        private Integer startLine;

        /**
         * Optional ending line number (1-based)
         */
        @JsonProperty("end_line")
        @JsonAlias("endLine")
        private Integer endLine;

        /**
         * Optional file encoding
         */
        private String encoding;
    }
}