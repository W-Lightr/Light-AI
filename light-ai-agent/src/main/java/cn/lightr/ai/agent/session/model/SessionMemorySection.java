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

/**
 * Session Memory 单个 Section
 *
 * 参考 Claude Code 的 Section 结构：
 * - Session Title
 * - Current State (关键：压缩后连续性)
 * - Task specification
 * - Files and Functions
 * - Workflow
 * - Errors & Corrections (关键：避免重复错误)
 * - Codebase and System Documentation
 * - Learnings
 * - Key results
 * - Worklog
 *
 * @author Lightr
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SessionMemorySection {

    /**
     * Section 名称
     */
    private String name;

    /**
     * Markdown 内容
     */
    private String content;

    /**
     * 估算 Token 数量
     */
    private int estimatedTokens;

    /**
     * 最后更新时间
     */
    private LocalDateTime lastUpdated;

    // ============ Section 名称常量（对应 Claude Code） ============

    /**
     * 会话标题
     */
    public static final String SESSION_TITLE = "session_title";

    /**
     * 当前状态（关键：压缩后连续性）
     */
    public static final String CURRENT_STATE = "current_state";

    /**
     * 任务规格
     */
    public static final String TASK_SPEC = "task_spec";

    /**
     * 文件和函数
     */
    public static final String FILES = "files";

    /**
     * 工作流程
     */
    public static final String WORKFLOW = "workflow";

    /**
     * 错误和纠正（关键：避免重复错误）
     */
    public static final String ERRORS = "errors";

    /**
     * 系统文档
     */
    public static final String CODEBASE = "codebase";

    /**
     * 学习经验
     */
    public static final String LEARNINGS = "learnings";

    /**
     * 关键结果
     */
    public static final String KEY_RESULTS = "key_results";

    /**
     * 工作日志
     */
    public static final String WORKLOG = "worklog";

    /**
     * 决策记录（兼容旧版本）
     */
    public static final String DECISIONS = "decisions";

    /**
     * 计算 Token 数量（简单估算：4字符/token）
     * 参考 Claude Code 的 roughTokenCountEstimation
     */
    public int calculateTokens() {
        if (content == null || content.isEmpty()) {
            return 0;
        }
        return content.length() / 4;
    }

    /**
     * 获取 Section 的中文描述
     */
    public String getDescription() {
        return switch (name) {
            case SESSION_TITLE -> "简短描述会话主题（5-10字）";
            case CURRENT_STATE -> "当前正在做什么？待完成的任务。下一步行动。";
            case TASK_SPEC -> "用户要求构建什么？设计决策或解释性上下文";
            case FILES -> "重要文件有哪些？简述其内容和相关性";
            case WORKFLOW -> "常用的 bash 命令及其顺序？如何解释输出？";
            case ERRORS -> "遇到的错误及修复方法。用户纠正了什么？失败的方法应避免重复";
            case CODEBASE -> "重要的系统组件？它们如何工作/协作？";
            case LEARNINGS -> "什么方法有效？什么无效？应避免什么？";
            case KEY_RESULTS -> "用户要求的具体输出（如答案、表格等），请在此重复确切结果";
            case WORKLOG -> "按步骤简要记录：尝试了什么、完成了什么";
            case DECISIONS -> "关键决策和推理过程";
            default -> "";
        };
    }
}