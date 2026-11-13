package ps.lylb.ai.knowledge.service;

/**
 * 知识生产线审计服务（只插不改）
 * 回答"知识从哪来、被谁改、怎么恢复"：
 * CONFIG_CHANGE=配置决定数据怎么变成知识，必须可追溯；SYNC_BATCH=批次 diff 报告；MANUAL_OP=人工/异常操作
 */
public interface KnowledgeAuditService {

    /**
     * 记录审计（失败不阻断主流程，仅告警日志）
     *
     * @param auditType  CONFIG_CHANGE/SYNC_BATCH/MANUAL_OP
     * @param operator   操作人（system=同步任务）
     * @param objectType 对象类型：CONFIG/DATASET/DOCUMENT/SOURCE
     * @param objectId   对象ID
     * @param beforeJson 变更前快照
     * @param afterJson  变更后快照
     * @param batchId    关联批次号
     * @param remark     备注
     */
    void record(String auditType, String operator, String objectType, String objectId,
                String beforeJson, String afterJson, String batchId, String remark);
}
