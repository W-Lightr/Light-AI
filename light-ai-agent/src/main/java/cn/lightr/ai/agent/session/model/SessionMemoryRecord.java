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
 * 参考 Claude Code 的 Session Memory 设计：
 * - Markdown 格式存储
 * - 多个 Section 组成
 * - 压缩时直接使用，不调用 LLM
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
     * 原始 Markdown 内容（LLM 输出的完整内容）
     */
    private String rawMarkdown;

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
     * 转换为完整 Markdown 格式
     * 包含所有 Section 的标题和描述
     */
    public String toMarkdown() {
        StringBuilder sb = new StringBuilder();

        // 添加标题
        if (rawMarkdown != null && !rawMarkdown.isEmpty()) {
            // 如果有原始 Markdown，直接返回
            return rawMarkdown;
        }

        // 否则从 Sections 构建
        // 添加各 Section（按固定顺序）
        appendSectionMarkdown(sb, SessionMemorySection.SESSION_TITLE, "Session Title");
        appendSectionMarkdown(sb, SessionMemorySection.CURRENT_STATE, "Current State");
        appendSectionMarkdown(sb, SessionMemorySection.TASK_SPEC, "Task specification");
        appendSectionMarkdown(sb, SessionMemorySection.FILES, "Files and Functions");
        appendSectionMarkdown(sb, SessionMemorySection.WORKFLOW, "Workflow");
        appendSectionMarkdown(sb, SessionMemorySection.ERRORS, "Errors & Corrections");
        appendSectionMarkdown(sb, SessionMemorySection.CODEBASE, "Codebase and System Documentation");
        appendSectionMarkdown(sb, SessionMemorySection.LEARNINGS, "Learnings");
        appendSectionMarkdown(sb, SessionMemorySection.KEY_RESULTS, "Key results");
        appendSectionMarkdown(sb, SessionMemorySection.WORKLOG, "Worklog");

        return sb.toString();
    }

    private void appendSectionMarkdown(StringBuilder sb, String sectionKey, String title) {
        SessionMemorySection section = sections.get(sectionKey);
        sb.append("# ").append(title).append("\n");

        // 添加描述行
        String description = section != null ? section.getDescription() :
            SessionMemorySection.builder().name(sectionKey).build().getDescription();
        if (description != null && !description.isEmpty()) {
            sb.append("_").append(description).append("_\n");
        }

        // 添加内容
        if (section != null && section.getContent() != null && !section.getContent().isEmpty()) {
            sb.append(section.getContent()).append("\n");
        }
        sb.append("\n");
    }

    /**
     * 获取摘要格式（用于注入 LLM）
     * 只包含有内容的 Section
     *
     * 参考 Claude Code 的 sessionMemoryCompact.ts：
     * - 压缩时直接使用已提取的内容
     * - 截断超长 Section
     * - 不调用 LLM
     */
    public String toSummaryMarkdown() {
        StringBuilder sb = new StringBuilder();

        // 添加会话摘要标识
        sb.append("<session-memory-summary>\n");

        // 只包含有内容的 Section，按优先级顺序
        String[] priorityOrder = {
            SessionMemorySection.CURRENT_STATE,   // 最重要：压缩后连续性
            SessionMemorySection.TASK_SPEC,
            SessionMemorySection.FILES,
            SessionMemorySection.ERRORS,          // 重要：避免重复错误
            SessionMemorySection.KEY_RESULTS,
            SessionMemorySection.WORKLOG
        };

        for (String key : priorityOrder) {
            SessionMemorySection section = sections.get(key);
            if (section != null && section.getContent() != null && !section.getContent().isEmpty()) {
                sb.append("# ").append(formatSectionTitle(key)).append("\n");
                sb.append(section.getContent()).append("\n\n");
            }
        }

        sb.append("</session-memory-summary>");
        return sb.toString();
    }

    /**
     * 格式化 Section 标题
     */
    private String formatSectionTitle(String key) {
        return switch (key) {
            case SessionMemorySection.SESSION_TITLE -> "Session Title";
            case SessionMemorySection.CURRENT_STATE -> "Current State";
            case SessionMemorySection.TASK_SPEC -> "Task Specification";
            case SessionMemorySection.FILES -> "Files";
            case SessionMemorySection.WORKFLOW -> "Workflow";
            case SessionMemorySection.ERRORS -> "Errors & Corrections";
            case SessionMemorySection.CODEBASE -> "Codebase";
            case SessionMemorySection.LEARNINGS -> "Learnings";
            case SessionMemorySection.KEY_RESULTS -> "Key Results";
            case SessionMemorySection.WORKLOG -> "Worklog";
            case SessionMemorySection.DECISIONS -> "Decisions";
            default -> key.replace("_", " ").toUpperCase();
        };
    }

    /**
     * 检查是否有实质内容
     */
    public boolean hasContent() {
        for (SessionMemorySection section : sections.values()) {
            if (section.getContent() != null && !section.getContent().trim().isEmpty()) {
                return true;
            }
        }
        return false;
    }
}