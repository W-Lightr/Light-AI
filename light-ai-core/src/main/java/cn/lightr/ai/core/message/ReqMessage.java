package cn.lightr.ai.core.message;

import cn.lightr.ai.core.tool.ToolCall;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 请求消息类
 * 用于请求中的消息，不包含响应相关字段
 *
 * @author Lightr
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ReqMessage {

    /**
     * 消息角色
     */
    @JsonProperty("role")
    private MessageRole role;

    /**
     * 消息内容
     */
    @JsonProperty("content")
    private String content;

    /**
     * 工具调用（仅 ASSISTANT 消息携带，用于手动工具循环回填）
     */
    @JsonProperty("tool_calls")
    private List<ToolCall> toolCalls;

    /**
     * 消息名称（可选，用于多用户对话）
     */
    @JsonProperty("name")
    private String name;

    /**
     * 快捷创建用户消息
     */
    public static ReqMessage user(String content) {
        return ReqMessage.builder()
                .role(MessageRole.USER)
                .content(content)
                .build();
    }

    /**
     * 快捷创建助手消息
     */
    public static ReqMessage assistant(String content) {
        return ReqMessage.builder()
                .role(MessageRole.ASSISTANT)
                .content(content)
                .build();
    }

    /**
     * 快捷创建系统消息
     */
    public static ReqMessage system(String content) {
        return ReqMessage.builder()
                .role(MessageRole.SYSTEM)
                .content(content)
                .build();
    }
}
