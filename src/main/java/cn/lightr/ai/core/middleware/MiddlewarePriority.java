package cn.lightr.ai.core.middleware;

/**
 * 中间件优先级常量
 * 优先级数字越小，执行顺序越靠前（越外层）
 *
 * @author Lightr
 */
public final class MiddlewarePriority {

    private MiddlewarePriority() {
        // 防止实例化
    }

    // ============ 系统保留优先级范围: 1-99 ============

    /**
     * 重试中间件 - 最高优先级（最外层）
     * 应该在最外层，这样才能对整个调用链进行重试
     */
    public static final int RETRY = 1;

    /**
     * 请求日志记录中间件 - 高优先级
     * 应该在重试内部，可以记录每次请求的完整数据
     */
    public static final int REQUEST_LOGGER = 2;

    /**
     * 统一日志中间件 - 中等优先级
     * 在最内层，记录基础日志信息
     */
    public static final int UNIFIED_LOGGING = 3;

    // ============ 用户自定义优先级范围: 100+ ============

    /**
     * 用户自定义中间件的默认优先级
     */
    public static final int USER_DEFAULT = 100;

    /**
     * 用户自定义中间件的最低优先级（最内层）
     */
    public static final int USER_LOWEST = Integer.MAX_VALUE;
}
