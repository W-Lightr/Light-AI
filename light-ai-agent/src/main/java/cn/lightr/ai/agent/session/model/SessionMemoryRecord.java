package cn.lightr.ai.agent.session.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

/**
 * Session Memory 记录
 * 结构化存储 Agent 任务执行状态
 *
 * @author Lightr
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SessionMemoryRecord {

    /**
     * Session ID
     */
    private String sessionId;

    /**
     * 关联的 Plan ID
     */
    private String rootPlanId;

    /**
     * 用户原始请求
     */
    private String userRequest;

    /**
     * 各 Section 内容
     */
    @Builder.Default
    private Map<String, SessionMemorySection> sections = new HashMap<>();

    /**
     * 估算总 Token 数量
     */
    private int estimatedTokens;

    /**
     * 创建时间
     */
    private LocalDateTime createdAt;

    /**
     * 最后更新时间
     */
    private LocalDateTime updatedAt;

    /**
     * 最后提取时间
     */
    private LocalDateTime lastExtractionTime;

    /**
     * 获取或创建 Section
     */
    public SessionMemorySection getSection(String name) {
        return sections.computeIfAbsent(name, k -> SessionMemorySection.builder()
            .name(k)
            .content("")
            .lastUpdated(LocalDateTime.now())
            .build());
    }

    /**
     * 更新 Section 内容
     */
    public void updateSection(String name, String content) {
        SessionMemorySection section = getSection(name);
        section.setContent(content);
        section.setLastUpdated(LocalDateTime.now());
        section.setEstimatedTokens(section.calculateTokens());
        this.updatedAt = LocalDateTime.now();
        recalculateTotalTokens();
    }

    /**
     * 重新计算总 Token 数量
     */
    public void recalculateTotalTokens() {
        int total = 0;
        for (SessionMemorySection section : sections.values()) {
            total += section.getEstimatedTokens();
        }
        this.estimatedTokens = total;
    }

    /**
     * 转换为 Markdown 格式
     */
    public String toMarkdown() {
        StringBuilder sb = new StringBuilder();

        // 添加标题
        sb.append("# Session: ").append(sessionId).append("\n\n");

        // 添加用户请求
        if (userRequest != null && !userRequest.isEmpty()) {
            sb.append("## User Request\n");
            sb.append(userRequest).append("\n\n");
        }

        // 添加各 Section（按固定顺序）
        appendSectionMarkdown(sb, SessionMemorySection.CURRENT_STATE, "Current State", "当前正在做什么、下一步行动");
        appendSectionMarkdown(sb, SessionMemorySection.FILES, "Files", "涉及的文件及说明");
        appendSectionMarkdown(sb, SessionMemorySection.ERRORS, "Errors", "遇到的错误及修复方法");
        appendSectionMarkdown(sb, SessionMemorySection.WORKLOG, "Worklog", "步骤日志");
        appendSectionMarkdown(sb, SessionMemorySection.DECISIONS, "Decisions", "关键决策");
        appendSectionMarkdown(sb, SessionMemorySection.KEY_RESULTS, "Key Results", "重要输出结果");

        return sb.toString();
    }

    private void appendSectionMarkdown(StringBuilder sb, String sectionKey, String title, String description) {
        SessionMemorySection section = sections.get(sectionKey);
        sb.append("## ").append(title).append("\n");
        sb.append("_").append(description).append("_\n");
        if (section != null && section.getContent() != null && !section.getContent().isEmpty()) {
            sb.append(section.getContent()).append("\n");
        }
        sb.append("\n");
    }

    /**
     * 获取摘要格式（用于注入 LLM）
     */
    public String toSummaryMarkdown() {
        StringBuilder sb = new StringBuilder();

        // 只包含有内容的 Section
        for (String key : new String[]{
            SessionMemorySection.CURRENT_STATE,
            SessionMemorySection.FILES,
            SessionMemorySection.ERRORS,
            SessionMemorySection.WORKLOG,
            SessionMemorySection.KEY_RESULTS
        }) {
            SessionMemorySection section = sections.get(key);
            if (section != null && section.getContent() != null && !section.getContent().isEmpty()) {
                sb.append("# ").append(key.replace("_", " ").toUpperCase()).append("\n");
                sb.append(section.getContent()).append("\n\n");
            }
        }

        return sb.toString();
    }
}