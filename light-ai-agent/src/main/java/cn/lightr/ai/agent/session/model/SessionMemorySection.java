package cn.lightr.ai.agent.session.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Session Memory 单个 Section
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

    /**
     * 默认 Section 名称常量
     */
    public static final String CURRENT_STATE = "current_state";
    public static final String FILES = "files";
    public static final String ERRORS = "errors";
    public static final String WORKLOG = "worklog";
    public static final String DECISIONS = "decisions";
    public static final String KEY_RESULTS = "key_results";

    /**
     * 计算 Token 数量（简单估算：4字符/token）
     */
    public int calculateTokens() {
        if (content == null || content.isEmpty()) {
            return 0;
        }
        return content.length() / 4;
    }
}