package cn.lightr.ai.mcp;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.io.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * @author Lightr
 * @date 2025/11/14
 * @Description MCP 客户端 负责与 MCP 服务器通信
 */
@Slf4j
@Component
public class McpClient {

    private final Map<String, Process> processes = new ConcurrentHashMap<>();
    private final Map<String, BufferedReader> readers = new ConcurrentHashMap<>();
    private final Map<String, BufferedWriter> writers = new ConcurrentHashMap<>();
    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * 启动 MCP 服务器
     */
    public Mono<Void> startServer(McpServer server) {
        return Mono.fromRunnable(() -> {
            try {
                if ("stdio".equals(server.getType())) {
                    startStdioServer(server);
                } else if ("sse".equals(server.getType())) {
                    startSseServer(server);
                }
                log.info("MCP 服务器启动成功: {}", server.getName());
            } catch (Exception e) {
                log.error("启动 MCP 服务器失败: {}", server.getName(), e);
                throw new RuntimeException("Failed to start MCP server", e);
            }
        });
    }

    /**
     * 启动 STDIO 类型的 MCP 服务器
     */
    private void startStdioServer(McpServer server) throws IOException {
        List<String> command = new ArrayList<>();
        command.add(server.getCommand());
        if (server.getArgs() != null) {
            command.addAll(server.getArgs());
        }

        ProcessBuilder pb = new ProcessBuilder(command);

        // 设置环境变量
        if (server.getEnv() != null) {
            Map<String, String> env = pb.environment();
            env.putAll(server.getEnv());
        }

        // 启动进程
        Process process = pb.start();
        processes.put(server.getId(), process);

        // 设置输入输出流
        BufferedReader reader = new BufferedReader(
                new InputStreamReader(process.getInputStream())
        );
        BufferedWriter writer = new BufferedWriter(
                new OutputStreamWriter(process.getOutputStream())
        );

        readers.put(server.getId(), reader);
        writers.put(server.getId(), writer);
    }

    /**
     * 启动 SSE 类型的 MCP 服务器
     */
    private void startSseServer(McpServer server) {
        // SSE 服务器通常是远程服务,不需要启动进程
        log.info("连接到 SSE 服务器: {}", server.getUrl());
    }

    /**
     * 停止 MCP 服务器
     */
    public Mono<Void> stopServer(String serverId) {
        return Mono.fromRunnable(() -> {
            Process process = processes.remove(serverId);
            if (process != null) {
                process.destroy();
            }

            try {
                BufferedReader reader = readers.remove(serverId);
                if (reader != null) {
                    reader.close();
                }

                BufferedWriter writer = writers.remove(serverId);
                if (writer != null) {
                    writer.close();
                }
            } catch (IOException e) {
                log.error("关闭 MCP 服务器流失败", e);
            }

            log.info("MCP 服务器已停止: {}", serverId);
        });
    }

    /**
     * 列出服务器的所有工具
     */
    public Mono<List<McpTool>> listTools(String serverId) {
        return sendRequest(serverId, Map.of(
                "method", "tools/list"
        )).map(response -> {
            // 解析响应中的工具列表
            List<McpTool> tools = new ArrayList<>();
            // TODO: 实现实际的解析逻辑
            return tools;
        });
    }

    /**
     * 调用 MCP 工具
     */
    public Mono<Object> callTool(String serverId, String toolName, Map<String, Object> arguments) {
        return sendRequest(serverId, Map.of(
                "method", "tools/call",
                "params", Map.of(
                        "name", toolName,
                        "arguments", arguments
                )
        ));
    }

    /**
     * 列出服务器的所有资源
     */
    public Mono<List<McpResource>> listResources(String serverId) {
        return sendRequest(serverId, Map.of(
                "method", "resources/list"
        )).map(response -> {
            // 解析响应中的资源列表
            List<McpResource> resources = new ArrayList<>();
            // TODO: 实现实际的解析逻辑
            return resources;
        });
    }

    /**
     * 读取资源内容
     */
    public Mono<String> readResource(String serverId, String uri) {
        return sendRequest(serverId, Map.of(
                "method", "resources/read",
                "params", Map.of("uri", uri)
        )).map(response -> {
            // 解析资源内容
            return response.toString();
        });
    }

    /**
     * 发送请求到 MCP 服务器
     */
    private Mono<Object> sendRequest(String serverId, Map<String, Object> request) {
        return Mono.fromCallable(() -> {
            BufferedWriter writer = writers.get(serverId);
            BufferedReader reader = readers.get(serverId);

            if (writer == null || reader == null) {
                throw new IllegalStateException("MCP server not connected: " + serverId);
            }

            // 发送请求
            String jsonRequest = objectMapper.writeValueAsString(request);
            writer.write(jsonRequest);
            writer.newLine();
            writer.flush();

            // 读取响应
            String jsonResponse = reader.readLine();
            return objectMapper.readValue(jsonResponse, Object.class);
        });
    }

    /**
     * 订阅服务器事件
     */
    public Flux<Map<String, Object>> subscribeToEvents(String serverId) {
        return Flux.create(sink -> {
            BufferedReader reader = readers.get(serverId);
            if (reader == null) {
                sink.error(new IllegalStateException("MCP server not connected: " + serverId));
                return;
            }

            // 持续读取事件
            try {
                String line;
                while ((line = reader.readLine()) != null) {
                    Map<String, Object> event = objectMapper.readValue(line, Map.class);
                    sink.next(event);
                }
                sink.complete();
            } catch (IOException e) {
                sink.error(e);
            }
        });
    }
}
