package cn.lightr.ai.core.message;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @author Lightr
 * @Description Token 使用统计
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TokenUsage {

    /**
     * 提示词 token 数
     */
    @JsonProperty("promptTokens")
    private Integer promptTokens;

    /**
     * 完成 token 数
     */
    @JsonProperty("completionTokens")
    private Integer completionTokens;

    /**
     * 总 token 数
     */
    @JsonProperty("totalTokens")
    private Integer totalTokens;

    /**
     * 计算总 token 数
     */
    public int calculateTotal() {
        int prompt = promptTokens != null ? promptTokens : 0;
        int completion = completionTokens != null ? completionTokens : 0;
        return prompt + completion;
    }
}
