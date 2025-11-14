package cn.lightr.ai.knowledge;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Map;

/**
 * @author Lightr
 * @Description 文档类
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Document {

    /**
     * 文档 ID
     */
    @JsonProperty("id")
    private String id;

    /**
     * 文档内容
     */
    @JsonProperty("content")
    private String content;

    /**
     * 文档标题
     */
    @JsonProperty("title")
    private String title;

    /**
     * 文档来源
     */
    @JsonProperty("source")
    private String source;

    /**
     * 所属知识库 ID
     */
    @JsonProperty("knowledgeBaseId")
    private String knowledgeBaseId;

    /**
     * 嵌入向量
     */
    @JsonProperty("embedding")
    private float[] embedding;

    /**
     * 创建时间
     */
    @JsonProperty("createdAt")
    @Builder.Default
    private Instant createdAt = Instant.now();

    /**
     * 元数据
     */
    @JsonProperty("metadata")
    private Map<String, Object> metadata;
}
