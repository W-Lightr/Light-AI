package cn.lightr.ai.knowledge;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @author Lightr
 * @Description 搜索结果
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SearchResult {

    /**
     * 文档
     */
    private Document document;

    /**
     * 相似度分数 (0-1)
     */
    private Double score;

    /**
     * 排名
     */
    private Integer rank;
}
