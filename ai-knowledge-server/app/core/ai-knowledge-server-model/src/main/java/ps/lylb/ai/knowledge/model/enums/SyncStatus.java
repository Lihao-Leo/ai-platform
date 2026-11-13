package ps.lylb.ai.knowledge.model.enums;

/**
 * 同步状态常量
 */
public final class SyncStatus {

    private SyncStatus() {}

    /** 文档同步成功 */
    public static final String SYNCED = "SYNCED";
    /** 等待同步 */
    public static final String PENDING = "PENDING";
    /** 同步失败 */
    public static final String FAILED = "FAILED";
    /** 已删除 */
    public static final String DELETED = "DELETED";
    /** 已重试 */
    public static final String RETRIED = "RETRIED";
    /** 已忽略 */
    public static final String IGNORED = "IGNORED";

    /** 同步记录 - 运行中 */
    public static final String RUNNING = "RUNNING";
    /** 同步记录 - 成功 */
    public static final String SUCCESS = "SUCCESS";
}
