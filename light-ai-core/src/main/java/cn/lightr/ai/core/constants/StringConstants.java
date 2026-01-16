package cn.lightr.ai.core.constants;

/**
 * 字符串常量类
 * 集中管理项目中常用的字符串常量
 *
 * @author lightr
 * @since 1.0.0
 */
public final class StringConstants {

    private StringConstants() {
        throw new UnsupportedOperationException("This is a utility class and cannot be instantiated");
    }

    /**
     * 角色相关常量
     */
    public static final class Role {
        private Role() {}

        public static final String USER = "user";
        public static final String ASSISTANT = "assistant";
        public static final String SYSTEM = "system";
        public static final String TOOL = "tool";
    }

    /**
     * 完成原因常量
     */
    public static final class FinishReason {
        private FinishReason() {}

        public static final String STOP = "stop";
        public static final String LENGTH = "length";
        public static final String CONTENT_FILTER = "content_filter";
        public static final String TOOL_CALLS = "tool_calls";
    }

    /**
     * JSON 属性名常量
     */
    public static final class JsonProperty {
        private JsonProperty() {}

        public static final String MODEL = "model";
        public static final String MESSAGES = "messages";
        public static final String MESSAGE = "message";
        public static final String ROLE = "role";
        public static final String CONTENT = "content";
        public static final String TEMPERATURE = "temperature";
        public static final String MAX_TOKENS = "max_tokens";
        public static final String TOP_P = "top_p";
        public static final String FREQUENCY_PENALTY = "frequency_penalty";
        public static final String PRESENCE_PENALTY = "presence_penalty";
        public static final String STREAM = "stream";
        public static final String STOP = "stop";
        public static final String N = "n";
        public static final String CHOICES = "choices";
        public static final String USAGE = "usage";
        public static final String FINISH_REASON = "finish_reason";
        public static final String DELTA = "delta";
        public static final String INDEX = "index";
    }

    /**
     * HTTP 相关常量
     */
    public static final class Http {
        private Http() {}

        public static final String CONTENT_TYPE = "Content-Type";
        public static final String AUTHORIZATION = "Authorization";
        public static final String BEARER = "Bearer ";
        public static final String APPLICATION_JSON = "application/json";
        public static final String TEXT_EVENT_STREAM = "text/event-stream";
        public static final String ACCEPT = "Accept";
        public static final String USER_AGENT = "User-Agent";
        public static final String OPENAI_VERSION = "OpenAI-Version";
    }

    /**
     * 提供商类型常量
     */
    public static final class Provider {
        private Provider() {}

        public static final String OPENAI = "openai";
        public static final String AZURE = "azure";
        public static final String ANTHROPIC = "anthropic";
        public static final String GOOGLE = "google";
        public static final String DEEPSEEK = "deepseek";
        public static final String MOONSHOT = "moonshot";
        public static final String QWEN = "qwen";
        public static final String CUSTOM = "custom";
    }

    /**
     * 配置相关常量
     */
    public static final class Config {
        private Config() {}

        public static final String PREFIX = "lightr.ai";
        public static final String PROVIDERS = "providers";
        public static final String ENABLED = "enabled";
        public static final String BASE_URL = "base-url";
        public static final String API_KEY = "api-key";
        public static final String DEFAULT_MODEL = "default-model";
        public static final String TIMEOUT = "timeout";
        public static final String RETRY = "retry";
        public static final String MAX_RETRIES = "max-retries";
        public static final String PROXY = "proxy";
    }

    /**
     * 错误消息常量
     */
    public static final class ErrorMessage {
        private ErrorMessage() {}

        public static final String PROVIDER_NOT_FOUND = "Provider not found: ";
        public static final String INVALID_PROVIDER_CONFIG = "Invalid provider configuration: ";
        public static final String API_KEY_REQUIRED = "API key is required";
        public static final String BASE_URL_REQUIRED = "Base URL is required";
        public static final String MODEL_REQUIRED = "Model is required";
        public static final String MESSAGE_REQUIRED = "Message is required";
        public static final String INVALID_TEMPERATURE = "Temperature must be between 0 and 2";
        public static final String INVALID_MAX_TOKENS = "Max tokens must be greater than 0";
        public static final String STREAM_CLOSED = "Stream has been closed";
        public static final String TIMEOUT_EXCEEDED = "Request timeout exceeded";
    }

    /**
     * 日志消息常量
     */
    public static final class LogMessage {
        private LogMessage() {}

        public static final String PROVIDER_REGISTERED = "Provider registered: {}";
        public static final String PROVIDER_REMOVED = "Provider removed: {}";
        public static final String REQUEST_SENT = "Sending request to provider: {}";
        public static final String RESPONSE_RECEIVED = "Response received from provider: {}";
        public static final String STREAM_STARTED = "Stream started for request: {}";
        public static final String STREAM_COMPLETED = "Stream completed for request: {}";
        public static final String MIDDLEWARE_EXECUTED = "Middleware executed: {}";
        public static final String CONFIG_LOADED = "Configuration loaded: {}";
    }

    /**
     * 对话相关常量
     */
    public static final class Conversation {
        private Conversation() {}

        public static final String DEFAULT_TITLE = "New Conversation";
        public static final String SYSTEM_MESSAGE_PREFIX = "[System] ";
        public static final String USER_MESSAGE_PREFIX = "[User] ";
        public static final String ASSISTANT_MESSAGE_PREFIX = "[Assistant] ";
    }

    /**
     * 文件相关常量
     */
    public static final class File {
        private File() {}

        public static final String CONFIG_JSON = "providers.json";
        public static final String CONFIG_YAML = "application.yml";
        public static final String CONFIG_PROPERTIES = "application.properties";
        public static final String META_INF_SPRING = "META-INF/spring";
        public static final String AUTO_CONFIGURATION_IMPORTS =
            "org.springframework.boot.autoconfigure.AutoConfiguration.imports";
    }

    /**
     * 默认值常量
     */
    public static final class Default {
        private Default() {}

        public static final double TEMPERATURE = 0.7;
        public static final int MAX_TOKENS = 2000;
        public static final double TOP_P = 1.0;
        public static final double FREQUENCY_PENALTY = 0.0;
        public static final double PRESENCE_PENALTY = 0.0;
        public static final int TIMEOUT_SECONDS = 60;
        public static final int MAX_RETRIES = 3;
        public static final int POOL_SIZE = 100;
        public static final int MAX_CONNECTIONS = 500;
        public static final boolean STREAM_ENABLED = false;
    }

    /**
     * 分隔符常量
     */
    public static final class Separator {
        private Separator() {}

        public static final String COMMA = ",";
        public static final String DOT = ".";
        public static final String COLON = ":";
        public static final String SEMICOLON = ";";
        public static final String SLASH = "/";
        public static final String BACKSLASH = "\\";
        public static final String DASH = "-";
        public static final String UNDERSCORE = "_";
        public static final String SPACE = " ";
        public static final String NEWLINE = "\n";
        public static final String EMPTY = "";
    }
}
