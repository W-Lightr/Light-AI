package cn.lightr.ai.agent.session.extractor;

import cn.lightr.ai.agent.recorder.entity.ActToolInfo;
import cn.lightr.ai.agent.recorder.entity.AgentExecutionRecord;
import cn.lightr.ai.agent.recorder.entity.ThinkActRecord;
import cn.lightr.ai.agent.session.model.SessionMemoryRecord;
import cn.lightr.ai.agent.session.model.SessionMemorySection;
import lombok.extern.slf4j.Slf4j;

import java.time.LocalDateTime;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 默认 Session Memory 提取器实现
 * 从 Agent 执行记录中提取结构化状态
 *
 * @author Lightr
 */
@Slf4j
public class DefaultSessionMemoryExtractor implements SessionMemoryExtractor {

    /**
     * 文件操作工具名称
     */
    private static final Set<String> FILE_TOOL_NAMES = Set.of(
        "fs-write_file", "fs-read_file", "fs-list_directory",
        "write_file", "read_file", "file_write", "file_read"
    );

    /**
     * 文件路径提取正则
     */
    private static final Pattern FILE_PATH_PATTERN = Pattern.compile(
        "(file_path|path|filepath)[\"']?\\s*[:=]\\s*[\"']([^\"']+)[\"']",
        Pattern.CASE_INSENSITIVE
    );

    @Override
    public String extractCurrentState(AgentExecutionRecord agent) {
        if (agent == null) {
            return "";
        }

        StringBuilder sb = new StringBuilder();

        // 当前状态
        String status = agent.getStatus() != null ? agent.getStatus().toString() : "UNKNOWN";
        sb.append("状态: ").append(status).append("\n");

        // Agent 名称和描述
        sb.append("Agent: ").append(agent.getAgentName()).append("\n");
        if (agent.getAgentDescription() != null) {
            sb.append("描述: ").append(agent.getAgentDescription()).append("\n");
        }

        // 当前步骤
        List<ThinkActRecord> steps = agent.getThinkActSteps();
        if (steps != null && !steps.isEmpty()) {
            ThinkActRecord lastStep = steps.get(steps.size() - 1);
            sb.append("当前步骤: ").append(lastStep.getStepNumber()).append("\n");

            // 下一步行动（基于最后一步的输出推断）
            if (lastStep.getActToolInfoList() != null && !lastStep.getActToolInfoList().isEmpty()) {
                sb.append("最近操作:\n");
                for (ActToolInfo tool : lastStep.getActToolInfoList()) {
                    sb.append("- ").append(tool.getName()).append("\n");
                }
            }
        }

        // 结果或错误
        if (agent.getResult() != null && !agent.getResult().isEmpty()) {
            sb.append("结果: ").append(truncate(agent.getResult(), 200)).append("\n");
        }
        if (agent.getErrorMessage() != null && !agent.getErrorMessage().isEmpty()) {
            sb.append("错误: ").append(truncate(agent.getErrorMessage(), 200)).append("\n");
        }

        return sb.toString();
    }

    @Override
    public String extractFiles(List<ThinkActRecord> records) {
        if (records == null || records.isEmpty()) {
            return "";
        }

        Map<String, String> fileMap = new LinkedHashMap<>();

        for (ThinkActRecord record : records) {
            if (record.getActToolInfoList() == null) {
                continue;
            }

            for (ActToolInfo tool : record.getActToolInfoList()) {
                if (FILE_TOOL_NAMES.contains(tool.getName())) {
                    // 从参数中提取文件路径
                    String filePath = extractFilePath(tool.getParameters());
                    if (filePath != null && !filePath.isEmpty()) {
                        String description = String.format("步骤 %d - %s",
                            record.getStepNumber(), tool.getName());
                        fileMap.put(filePath, description);
                    }
                }
            }
        }

        if (fileMap.isEmpty()) {
            return "";
        }

        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> entry : fileMap.entrySet()) {
            sb.append("- ").append(entry.getKey()).append("\n");
            sb.append("  ").append(entry.getValue()).append("\n");
        }

        return sb.toString();
    }

    @Override
    public String extractErrors(List<ThinkActRecord> records) {
        if (records == null || records.isEmpty()) {
            return "";
        }

        StringBuilder sb = new StringBuilder();
        List<String> errors = new ArrayList<>();

        for (ThinkActRecord record : records) {
            if (record.getActToolInfoList() == null) {
                continue;
            }

            for (ActToolInfo tool : record.getActToolInfoList()) {
                // 检查工具结果是否包含错误
                if (tool.getResult() != null && containsError(tool.getResult())) {
                    errors.add(String.format("步骤 %d - %s: %s",
                        record.getStepNumber(),
                        tool.getName(),
                        truncate(tool.getResult(), 150)));
                }
            }
        }

        // 也检查 Agent 级别的错误
        // （在 extractCurrentState 中处理）

        if (errors.isEmpty()) {
            return "无错误记录";
        }

        for (String error : errors) {
            sb.append("- ").append(error).append("\n");
        }

        return sb.toString();
    }

    @Override
    public String extractWorklog(List<ThinkActRecord> records) {
        if (records == null || records.isEmpty()) {
            return "";
        }

        StringBuilder sb = new StringBuilder();
        int stepCount = 0;

        for (ThinkActRecord record : records) {
            stepCount++;
            sb.append(stepCount).append(". ");

            // 步骤描述
            if (record.getThinkOutput() != null && !record.getThinkOutput().isEmpty()) {
                sb.append("思考: ").append(truncate(record.getThinkOutput(), 100));
            }

            // 工具调用
            if (record.getActToolInfoList() != null && !record.getActToolInfoList().isEmpty()) {
                sb.append(" | 工具: ");
                for (int i = 0; i < record.getActToolInfoList().size(); i++) {
                    ActToolInfo tool = record.getActToolInfoList().get(i);
                    sb.append(tool.getName());
                    if (i < record.getActToolInfoList().size() - 1) {
                        sb.append(", ");
                    }
                }
            }

            // 结果状态
            if (record.getActionResult() != null) {
                sb.append(" | 结果: ").append(truncate(record.getActionResult(), 50));
            }

            sb.append("\n");
        }

        return sb.toString();
    }

    @Override
    public String extractDecisions(List<ThinkActRecord> records) {
        if (records == null || records.isEmpty()) {
            return "";
        }

        StringBuilder sb = new StringBuilder();

        for (ThinkActRecord record : records) {
            // 从思考输出中提取决策
            if (record.getThinkOutput() != null && !record.getThinkOutput().isEmpty()) {
                // 简单提取：取思考内容的摘要
                String decision = truncate(record.getThinkOutput(), 150);
                sb.append("步骤 ").append(record.getStepNumber()).append(": ")
                    .append(decision).append("\n");
            }
        }

        return sb.toString();
    }

    @Override
    public String extractKeyResults(List<ThinkActRecord> records) {
        if (records == null || records.isEmpty()) {
            return "";
        }

        StringBuilder sb = new StringBuilder();

        for (ThinkActRecord record : records) {
            if (record.getActToolInfoList() == null) {
                continue;
            }

            for (ActToolInfo tool : record.getActToolInfoList()) {
                // 收集成功执行的重要工具结果
                if (tool.getResult() != null && !containsError(tool.getResult())) {
                    // 只收集短结果或关键信息
                    if (tool.getResult().length() < 200) {
                        sb.append("- ").append(tool.getName()).append(": ")
                            .append(tool.getResult()).append("\n");
                    }
                }
            }
        }

        return sb.toString();
    }

    @Override
    public SessionMemoryRecord build(String sessionId, String userRequest, AgentExecutionRecord agent) {
        SessionMemoryRecord record = SessionMemoryRecord.builder()
            .sessionId(sessionId)
            .rootPlanId(agent != null ? agent.getAgentId() : null)
            .userRequest(userRequest)
            .createdAt(LocalDateTime.now())
            .updatedAt(LocalDateTime.now())
            .sections(new HashMap<>())
            .build();

        // 提取各 Section
        if (agent != null) {
            record.updateSection(SessionMemorySection.CURRENT_STATE, extractCurrentState(agent));

            List<ThinkActRecord> steps = agent.getThinkActSteps();
            if (steps != null) {
                record.updateSection(SessionMemorySection.FILES, extractFiles(steps));
                record.updateSection(SessionMemorySection.ERRORS, extractErrors(steps));
                record.updateSection(SessionMemorySection.WORKLOG, extractWorklog(steps));
                record.updateSection(SessionMemorySection.DECISIONS, extractDecisions(steps));
                record.updateSection(SessionMemorySection.KEY_RESULTS, extractKeyResults(steps));
            }
        }

        record.setLastExtractionTime(LocalDateTime.now());
        record.recalculateTotalTokens();

        log.info("Built session memory for sessionId: {}, total tokens: {}",
            sessionId, record.getEstimatedTokens());

        return record;
    }

    @Override
    public String compressSection(String content, int targetTokens) {
        if (content == null || content.isEmpty()) {
            return content;
        }

        int currentTokens = content.length() / 4;
        if (currentTokens <= targetTokens) {
            return content;
        }

        // 按行压缩，保留前面的行
        int targetChars = targetTokens * 4;
        String[] lines = content.split("\n");
        StringBuilder sb = new StringBuilder();

        for (String line : lines) {
            if (sb.length() + line.length() + 1 > targetChars) {
                sb.append("\n... (已截断)");
                break;
            }
            sb.append(line).append("\n");
        }

        log.debug("Compressed section from {} to {} tokens", currentTokens, targetTokens);
        return sb.toString();
    }

    /**
     * 从 JSON 参数中提取文件路径
     */
    private String extractFilePath(String parameters) {
        if (parameters == null || parameters.isEmpty()) {
            return null;
        }

        Matcher matcher = FILE_PATH_PATTERN.matcher(parameters);
        if (matcher.find()) {
            return matcher.group(2);
        }

        return null;
    }

    /**
     * 检查内容是否包含错误
     */
    private boolean containsError(String content) {
        if (content == null) {
            return false;
        }
        String lower = content.toLowerCase();
        return lower.contains("error") ||
               lower.contains("exception") ||
               lower.contains("failed") ||
               lower.contains("失败") ||
               lower.contains("错误");
    }

    /**
     * 截断文本
     */
    private String truncate(String text, int maxLength) {
        if (text == null) {
            return "";
        }
        if (text.length() <= maxLength) {
            return text;
        }
        return text.substring(0, maxLength) + "...";
    }
}