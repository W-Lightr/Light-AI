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
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * List directory tool (JManus-aligned)
 * Lists contents of a directory with detailed information.
 *
 * @author Lightr
 */
@Slf4j
public class ListDirectoryTool extends AbstractBaseTool<ListDirectoryTool.ListDirInput> {

    public static final String NAME = "list_directory";
    public static final String SERVICE_GROUP = "fs";

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public ListDirectoryTool() {
        super(NAME, "List contents of a directory.", ListDirInput.class);
        setServiceGroup(SERVICE_GROUP);
    }

    @Override
    public String getDescription() {
        return "List all files and subdirectories in a directory. " +
            "Returns file names, sizes, modification times, and types.";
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
                "directory_path": {
                  "type": "string",
                  "description": "The absolute path to the directory to list (default: current directory)"
                },
                "pattern": {
                  "type": "string",
                  "description": "Optional glob pattern to filter files (e.g., '*.txt')"
                },
                "recursive": {
                  "type": "boolean",
                  "description": "Whether to list subdirectories recursively (default: false)"
                }
              },
              "required": []
            }
            """;
    }

    @Override
    public ToolExecuteResult run(ListDirInput input) {
        String dirPath = input.getDirectoryPath();
        String pattern = input.getPattern();
        boolean recursive = Boolean.TRUE.equals(input.getRecursive());

        // Default to current directory
        Path path = dirPath != null && !dirPath.isEmpty()
            ? Paths.get(dirPath)
            : Paths.get(".").toAbsolutePath();

        // Check if directory exists
        if (!Files.exists(path)) {
            log.warn("Directory not found: {}", path);
            return ToolExecuteResult.error("Directory not found: " + path);
        }

        // Check if it's a directory
        if (!Files.isDirectory(path)) {
            log.warn("Path is not a directory: {}", path);
            return ToolExecuteResult.error("Path is not a directory: " + path);
        }

        log.info("Listing directory: {} (pattern: {}, recursive: {})", path, pattern, recursive);

        try {
            StringBuilder result = new StringBuilder();
            result.append(String.format("Directory: %s\n\n", path.toAbsolutePath()));

            if (recursive) {
                listRecursive(path, pattern, result, 0);
            } else {
                listFlat(path, pattern, result);
            }

            log.info("Directory listed successfully");
            return new ToolExecuteResult(result.toString());

        } catch (IOException e) {
            log.error("Error listing directory: {}", path, e);
            return ToolExecuteResult.error("Error listing directory: " + e.getMessage());
        }
    }

    /**
     * List directory contents (non-recursive)
     */
    private void listFlat(Path dir, String pattern, StringBuilder result) throws IOException {
        try (Stream<Path> paths = Files.list(dir)) {
            List<Path> entries = paths
                .filter(p -> pattern == null || matchesPattern(p.getFileName().toString(), pattern))
                .sorted((a, b) -> {
                    // Directories first, then files
                    boolean aIsDir = Files.isDirectory(a);
                    boolean bIsDir = Files.isDirectory(b);
                    if (aIsDir && !bIsDir) return -1;
                    if (!aIsDir && bIsDir) return 1;
                    return a.getFileName().toString().compareToIgnoreCase(b.getFileName().toString());
                })
                .collect(Collectors.toList());

            if (entries.isEmpty()) {
                result.append("(empty directory)\n");
                return;
            }

            int fileCount = 0;
            int dirCount = 0;
            long totalSize = 0;

            result.append(String.format("%-40s %-12s %-20s %s\n",
                "Name", "Size", "Modified", "Type"));
            result.append("-".repeat(80)).append("\n");

            for (Path entry : entries) {
                try {
                    BasicFileAttributes attrs = Files.readAttributes(entry, BasicFileAttributes.class);
                    String name = entry.getFileName().toString();
                    String size = formatSize(attrs.size());
                    String modified = formatTime(attrs.lastModifiedTime());
                    String type = attrs.isDirectory() ? "DIR" : "FILE";

                    result.append(String.format("%-40s %-12s %-20s %s\n",
                        truncate(name, 40), size, modified, type));

                    if (attrs.isDirectory()) {
                        dirCount++;
                    } else {
                        fileCount++;
                        totalSize += attrs.size();
                    }
                } catch (IOException e) {
                    result.append(String.format("%-40s (error reading attributes)\n",
                        entry.getFileName()));
                }
            }

            result.append("\n");
            result.append(String.format("Summary: %d directories, %d files, %s total\n",
                dirCount, fileCount, formatSize(totalSize)));
        }
    }

    /**
     * List directory contents recursively
     */
    private void listRecursive(Path dir, String pattern, StringBuilder result, int depth) throws IOException {
        String indent = "  ".repeat(depth);

        try (Stream<Path> paths = Files.list(dir)) {
            List<Path> entries = paths
                .filter(p -> pattern == null || matchesPattern(p.getFileName().toString(), pattern))
                .sorted((a, b) -> {
                    boolean aIsDir = Files.isDirectory(a);
                    boolean bIsDir = Files.isDirectory(b);
                    if (aIsDir && !bIsDir) return -1;
                    if (!aIsDir && bIsDir) return 1;
                    return a.getFileName().toString().compareToIgnoreCase(b.getFileName().toString());
                })
                .collect(Collectors.toList());

            for (Path entry : entries) {
                String name = entry.getFileName().toString();
                boolean isDir = Files.isDirectory(entry);

                if (isDir) {
                    result.append(String.format("%s[DIR] %s/\n", indent, name));
                    listRecursive(entry, pattern, result, depth + 1);
                } else {
                    try {
                        long size = Files.size(entry);
                        result.append(String.format("%s      %s (%s)\n", indent, name, formatSize(size)));
                    } catch (IOException e) {
                        result.append(String.format("%s      %s (error)\n", indent, name));
                    }
                }
            }
        }
    }

    /**
     * Check if filename matches glob pattern
     */
    private boolean matchesPattern(String filename, String pattern) {
        if (pattern == null || pattern.isEmpty()) {
            return true;
        }
        // Simple glob matching
        String regex = pattern
            .replace(".", "\\.")
            .replace("*", ".*")
            .replace("?", ".");
        return filename.matches(regex);
    }

    /**
     * Format file size
     */
    private String formatSize(long bytes) {
        if (bytes < 1024) {
            return bytes + " B";
        } else if (bytes < 1024 * 1024) {
            return String.format("%.1f KB", bytes / 1024.0);
        } else if (bytes < 1024 * 1024 * 1024) {
            return String.format("%.1f MB", bytes / (1024.0 * 1024));
        } else {
            return String.format("%.1f GB", bytes / (1024.0 * 1024 * 1024));
        }
    }

    /**
     * Format file time
     */
    private String formatTime(FileTime time) {
        LocalDateTime dateTime = LocalDateTime.ofInstant(
            time.toInstant(), ZoneId.systemDefault());
        return dateTime.format(DATE_FORMATTER);
    }

    /**
     * Truncate string if too long
     */
    private String truncate(String s, int maxLength) {
        if (s.length() <= maxLength) {
            return s;
        }
        return s.substring(0, maxLength - 3) + "...";
    }

    @Override
    public ToolStateInfo getCurrentToolStateString() {
        return new ToolStateInfo(NAME, SERVICE_GROUP, "Directory listing tool ready");
    }

    @Override
    public void cleanup(String planId) {
        log.debug("ListDirectoryTool cleanup for planId: {}", planId);
    }

    /**
     * Input class for ListDirectory tool
     */
    @Data
    public static class ListDirInput {
        /**
         * The directory path to list
         */
        @JsonProperty("directory_path")
        @JsonAlias("directoryPath")
        private String directoryPath;

        /**
         * Optional glob pattern to filter files
         */
        private String pattern;

        /**
         * Whether to list recursively
         */
        private Boolean recursive;
    }
}