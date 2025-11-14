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
 * @Description 知识库定义
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class KnowledgeBase {

    /**
     * 知识库 ID
     */
    @JsonProperty("id")
    private String id;

    /**
     * 知识库名称
     */
    @JsonProperty("name")
    private String name;

    /**
     * 描述
     */
    @JsonProperty("description")
    private String description;

    /**
     * 嵌入模型
     */
    @JsonProperty("embeddingModel")
    private String embeddingModel;

    /**
     * 向量维度
     */
    @JsonProperty("dimension")
    private Integer dimension;

    /**
     * 文档数量
     */
    @JsonProperty("documentCount")
    @Builder.Default
    private Integer documentCount = 0;

    /**
     * 创建时间
     */
    @JsonProperty("createdAt")
    @Builder.Default
    private Instant createdAt = Instant.now();

    /**
     * 更新时间
     */
    @JsonProperty("updatedAt")
    private Instant updatedAt;

    /**
     * 元数据
     */
    @JsonProperty("metadata")
    private Map<String, Object> metadata;
}
