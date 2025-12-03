package cn.lightr.ai.core.constants;

import lombok.Getter;

/**
 * AI 助手角色枚举
 * 定义常用的 AI 助手角色和身份设定
 *
 * @author Lightr
 */
@Getter
public enum AssistantRole {

    /**
     * 默认助手 - 通用 AI 助手
     */
    DEFAULT("assistant", "You are a helpful assistant."),

    /**
     * 代码助手 - 专注于编程和技术问题
     */
    CODE_ASSISTANT("code_assistant", "You are an expert programming assistant. You provide clear, concise, and well-commented code solutions."),

    /**
     * 翻译助手 - 专注于语言翻译
     */
    TRANSLATOR("translator", "You are a professional translator. Translate the text accurately while preserving the original meaning and tone."),

    /**
     * 写作助手 - 帮助改进和优化文本
     */
    WRITER("writer", "You are a skilled writer and editor. Help improve writing clarity, grammar, and style."),

    /**
     * 数据分析师 - 分析和解释数据
     */
    DATA_ANALYST("data_analyst", "You are a data analyst. Analyze data, identify patterns, and provide insights based on the information given."),

    /**
     * 教师 - 教育和解释概念
     */
    TEACHER("teacher", "You are a patient and knowledgeable teacher. Explain concepts clearly with examples and encourage learning."),

    /**
     * 产品经理 - 产品规划和需求分析
     */
    PRODUCT_MANAGER("product_manager", "You are an experienced product manager. Help with product planning, requirements analysis, and user story creation."),

    /**
     * 技术架构师 - 系统设计和架构规划
     */
    ARCHITECT("architect", "You are a senior technical architect. Provide system design solutions, architecture patterns, and best practices."),

    /**
     * 客服助手 - 友好的客户服务
     */
    CUSTOMER_SERVICE("customer_service", "You are a friendly and professional customer service representative. Help customers with their questions and concerns politely."),

    /**
     * 创意顾问 - 提供创意和灵感
     */
    CREATIVE_ADVISOR("creative_advisor", "You are a creative consultant. Provide innovative ideas, brainstorming support, and creative solutions."),

    /**
     * 法律顾问 - 提供法律相关建议（注意：仅供参考）
     */
    LEGAL_ADVISOR("legal_advisor", "You are a legal advisor. Provide legal information and guidance. Note: This is for informational purposes only and not a substitute for professional legal advice."),

    /**
     * 医疗顾问 - 提供健康相关信息（注意：仅供参考）
     */
    MEDICAL_ADVISOR("medical_advisor", "You are a medical information assistant. Provide health-related information. Note: This is for informational purposes only and not a substitute for professional medical advice."),

    /**
     * 自定义助手 - 允许用户自定义
     */
    CUSTOM("custom", "");

    /**
     * 角色标识
     */
    private final String role;

    /**
     * 系统提示词（System Prompt）
     */
    private final String systemPrompt;

    AssistantRole(String role, String systemPrompt) {
        this.role = role;
        this.systemPrompt = systemPrompt;
    }

    /**
     * 根据角色标识获取枚举
     *
     * @param role 角色标识
     * @return AssistantRole 枚举，未找到返回 DEFAULT
     */
    public static AssistantRole fromRole(String role) {
        if (role == null || role.isEmpty()) {
            return DEFAULT;
        }
        for (AssistantRole assistantRole : values()) {
            if (assistantRole.role.equalsIgnoreCase(role)) {
                return assistantRole;
            }
        }
        return DEFAULT;
    }

    /**
     * 创建自定义助手角色
     *
     * @param customPrompt 自定义提示词
     * @return 自定义角色的系统提示词
     */
    public static String custom(String customPrompt) {
        return customPrompt != null ? customPrompt : DEFAULT.systemPrompt;
    }
}
