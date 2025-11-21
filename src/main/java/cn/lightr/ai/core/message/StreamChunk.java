package cn.lightr.ai.core.message;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 流式响应块
 * 包含完整的流式数据：内容、推理、元数据等
 *
 * @author Lightr
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StreamChunk {

    /**
     * 内容分块（常规输出）
     */
    private String content;

    /**
     * 推理内容分块（o1/o3模型）
     */
    private String reasoning;

    /**
     * 是否为推理块
     */
    private boolean reasoningBlock;

    /**
     * 分块索引
     */
    private Integer index;

    /**
     * 完成原因（仅最后一块）
     */
    private String finishReason;

    /**
     * 是否为最后一块
     */
    private boolean isLast;

    /**
     * 元数据（可选）
     */
    private Object metadata;

    /**
     * 创建内容块
     */
    public static StreamChunk content(String content) {
        return StreamChunk.builder()
                .content(content)
                .reasoningBlock(false)
                .isLast(false)
                .build();
    }

    /**
     * 创建推理块
     */
    public static StreamChunk reasoning(String reasoning) {
        return StreamChunk.builder()
                .reasoning(reasoning)
                .reasoningBlock(true)
                .isLast(false)
                .build();
    }

    /**
     * 创建完成块
     */
    public static StreamChunk done(String finishReason) {
        return StreamChunk.builder()
                .finishReason(finishReason)
                .isLast(true)
                .build();
    }

    /**
     * 获取实际内容（内容或推理）
     */
    public String getActualContent() {
        return reasoningBlock ? reasoning : content;
    }

    /**
     * 是否有内容
     */
    public boolean hasContent() {
        return (content != null && !content.isEmpty()) ||
               (reasoning != null && !reasoning.isEmpty());
    }
}
