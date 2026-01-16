package cn.lightr.ai.core.config;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @author Lightr
 * 速率限制配置
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RateLimitConfig {

    /**
     * 每分钟最大请求数
     */
    @JsonProperty("requestsPerMinute")
    private Integer requestsPerMinute;

    /**
     * 每小时最大请求数
     */
    @JsonProperty("requestsPerHour")
    private Integer requestsPerHour;

    /**
     * 每天最大请求数
     */
    @JsonProperty("requestsPerDay")
    private Integer requestsPerDay;

    /**
     * 每分钟最大 token 数
     */
    @JsonProperty("tokensPerMinute")
    private Integer tokensPerMinute;
}
