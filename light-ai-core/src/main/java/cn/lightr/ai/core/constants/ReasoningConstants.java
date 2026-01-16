package cn.lightr.ai.core.constants;

/**
 * AI 思考参数常量
 * 用于存储不同厂商提供的思考相关参数
 *
 * @author Lightr
 */
public class ReasoningConstants {

    /**
     * OpenAI 思考参数
     */
    public static class OpenAI {
        /**
         * 推理努力程度参数名
         */
        public static final String REASONING_EFFORT = "reasoning_effort";

        /**
         * 推理努力程度：低
         */
        public static final String EFFORT_LOW = "low";

        /**
         * 推理努力程度：中
         */
        public static final String EFFORT_MEDIUM = "medium";

        /**
         * 推理努力程度：高
         */
        public static final String EFFORT_HIGH = "high";

        /**
         * 所有有效的推理努力程度值
         */
        public static final String[] VALID_EFFORTS = {EFFORT_LOW, EFFORT_MEDIUM, EFFORT_HIGH};

        /**
         * 推理摘要参数名
         */
        public static final String REASONING_SUMMARY = "reasoning_summary";

        /**
         * 推理摘要：简洁
         */
        public static final String SUMMARY_CONCISE = "concise";

        /**
         * 推理摘要：详细
         */
        public static final String SUMMARY_DETAILED = "detailed";

        /**
         * 推理摘要：关闭
         */
        public static final String SUMMARY_OFF = "off";

        /**
         * 所有有效的推理摘要值
         */
        public static final String[] VALID_SUMMARIES = {SUMMARY_CONCISE, SUMMARY_DETAILED, SUMMARY_OFF};

        /**
         * 验证推理努力程度是否有效
         *
         * @param effort 推理努力程度
         * @return 是否有效
         */
        public static boolean isValidEffort(String effort) {
            if (effort == null) {
                return false;
            }
            for (String valid : VALID_EFFORTS) {
                if (valid.equals(effort)) {
                    return true;
                }
            }
            return false;
        }

        /**
         * 验证推理摘要是否有效
         *
         * @param summary 推理摘要
         * @return 是否有效
         */
        public static boolean isValidSummary(String summary) {
            if (summary == null) {
                return false;
            }
            for (String valid : VALID_SUMMARIES) {
                if (valid.equals(summary)) {
                    return true;
                }
            }
            return false;
        }
    }

    /**
     * Anthropic (Claude) 思考参数
     * 预留给未来扩展
     */
    public static class Anthropic {
        /**
         * 思考预算参数名（如果有）
         */
        public static final String THINKING_BUDGET = "thinking_budget";
    }

    /**
     * Google (Gemini) 思考参数
     * 预留给未来扩展
     */
    public static class Google {
        /**
         * 思考模式参数名（如果有）
         */
        public static final String THINKING_MODE = "thinking_mode";
    }

    /**
     * 智谱 AI 思考参数
     * 预留给未来扩展
     */
    public static class ZhiPu {
        /**
         * 思考深度参数名（如果有）
         */
        public static final String THINKING_DEPTH = "thinking_depth";
    }

    /**
     * 通用思考参数
     */
    public static class Common {
        /**
         * 是否启用思考模式
         */
        public static final String ENABLE_REASONING = "enable_reasoning";

        /**
         * 思考内容字段名
         */
        public static final String REASONING_CONTENT = "reasoning_content";

        /**
         * 推理令牌数字段名
         */
        public static final String REASONING_TOKENS = "reasoning_tokens";
    }

    private ReasoningConstants() {
        // 私有构造函数，防止实例化
    }
}
