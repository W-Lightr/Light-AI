package cn.lightr.ai.core.middleware;

/**
 * 中间件优先级常量定义
 *
 * <p>数字越小，优先级越高（越早执行）。
 * 系统保留优先级范围：1-99
 * 用户自定义优先级建议从 100 开始
 *
 * @author lightr
 * @since 1.0.0
 */
public class MiddlewarePriority {

    public static final int REQUEST_LOGGER = 1;

    /**
     * 重试边界中间件优先级
     * 这是一个空中间件，用于在 RetryMiddleware 和 RequestLoggerMiddleware 之间建立边界
     * 确保 RequestLoggerMiddleware 能够接收到 RetryMiddleware 捕获的错误信号
     */
    public static final int RETRY_BOUNDARY = 2;

    /**
     * 重试中间件优先级
     * 处理请求失败时的重试逻辑
     */
    public static final int RETRY = 10;

    /**
     * 统一日志记录中间件优先级
     * 记录每次 AI 调用的详细日志（包括每次重试）
     */
    public static final int UNIFIED_LOGGING = 11;

    /**
     * 用户自定义中间件默认优先级
     * 建议用户从这个值开始定义自己的中间件优先级
     */
    public static final int USER_DEFAULT = 100;

    /**
     * 用户自定义中间件最低优先级（最后执行）
     */
    public static final int USER_LOWEST = Integer.MAX_VALUE;

    private MiddlewarePriority() {
        // 工具类，不允许实例化
    }
}
