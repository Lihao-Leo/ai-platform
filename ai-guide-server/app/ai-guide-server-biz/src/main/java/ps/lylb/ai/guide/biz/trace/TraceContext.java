package ps.lylb.ai.guide.biz.trace;

import lombok.Data;

/**
 * 链路上下文（Servlet 栈 ThreadLocal）
 * 由 web 层 TraceContextFilter 从网关注入的 X-Trace-Id / X-Caller-Id 头初始化
 */
public final class TraceContext {

    private static final ThreadLocal<Context> HOLDER = new ThreadLocal<>();

    private TraceContext() {}

    @Data
    public static class Context {
        private String traceId;
        private String callerId;
    }

    public static void init(String traceId, String callerId) {
        Context ctx = new Context();
        ctx.setTraceId(traceId);
        ctx.setCallerId(callerId);
        HOLDER.set(ctx);
    }

    public static Context get() {
        return HOLDER.get();
    }

    public static String getTraceId() {
        Context ctx = HOLDER.get();
        return ctx == null ? null : ctx.getTraceId();
    }

    public static String getCallerId() {
        Context ctx = HOLDER.get();
        return ctx == null ? null : ctx.getCallerId();
    }

    public static void clear() {
        HOLDER.remove();
    }
}
