package cn.lightr.ai.core.config;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @author Lightr
 * 代理配置
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProxyConfig {

    @JsonProperty("enabled")
    @Builder.Default
    private Boolean enabled = false;

    @JsonProperty("host")
    private String host;

    @JsonProperty("port")
    private Integer port;

    @JsonProperty("protocol")
    @Builder.Default
    private String protocol = "http";

    @JsonProperty("username")
    private String username;

    @JsonProperty("password")
    private String password;

    /**
     * 是否禁用 SSL 证书验证（insecure 模式）
     * 默认为 false（启用证书验证）
     * 仅用于开发环境，生产环境不建议使用
     */
    @JsonProperty("insecure")
    @Builder.Default
    private Boolean insecure = false;

    /**
     * 构建代理 URL
     */
    public String toUrl() {
        if (!enabled || host == null || port == null) {
            return null;
        }

        StringBuilder url = new StringBuilder(protocol).append("://");

        if (username != null && password != null) {
            url.append(username).append(":").append(password).append("@");
        }

        url.append(host).append(":").append(port);
        return url.toString();
    }
}
