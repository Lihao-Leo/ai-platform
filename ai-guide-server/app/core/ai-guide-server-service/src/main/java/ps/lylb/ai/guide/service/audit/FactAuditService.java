package ps.lylb.ai.guide.service.audit;

import ps.lylb.ai.guide.model.facts.ExcludedItem;
import ps.lylb.ai.guide.model.facts.FactItem;

import java.util.List;

/**
 * 事实审计服务（R4：ai_message_fact 覆盖率 100%，不依赖可采样的观测栈）
 */
public interface FactAuditService {

    /**
     * 批量落库（一次请求一条批量 insert；失败重试1次，仍失败告警不阻断响应）
     *
     * @param context 审计上下文（请求/会话/链路信息）
     * @param facts   核验事实（含存活与 UNKNOWN）
     * @param excluded 剔除明细
     */
    void recordBatch(AuditContext context, List<FactItem> facts, List<ExcludedItem> excluded);

    /**
     * 审计上下文
     */
    class AuditContext {
        private String messageId;
        private String sessionId;
        private String userId;
        private String storeCode;
        private String traceId;
        private String grade;
        private String verifyBatchId;
        private String degradeLevel;
        private long verifyCostMs;

        public AuditContext messageId(String v) {
            this.messageId = v;
            return this;
        }

        public AuditContext sessionId(String v) {
            this.sessionId = v;
            return this;
        }

        public AuditContext userId(String v) {
            this.userId = v;
            return this;
        }

        public AuditContext storeCode(String v) {
            this.storeCode = v;
            return this;
        }

        public AuditContext traceId(String v) {
            this.traceId = v;
            return this;
        }

        public AuditContext grade(String v) {
            this.grade = v;
            return this;
        }

        public AuditContext verifyBatchId(String v) {
            this.verifyBatchId = v;
            return this;
        }

        public AuditContext degradeLevel(String v) {
            this.degradeLevel = v;
            return this;
        }

        public AuditContext verifyCostMs(long v) {
            this.verifyCostMs = v;
            return this;
        }

        public String getMessageId() {
            return messageId;
        }

        public String getSessionId() {
            return sessionId;
        }

        public String getUserId() {
            return userId;
        }

        public String getStoreCode() {
            return storeCode;
        }

        public String getTraceId() {
            return traceId;
        }

        public String getGrade() {
            return grade;
        }

        public String getVerifyBatchId() {
            return verifyBatchId;
        }

        public String getDegradeLevel() {
            return degradeLevel;
        }

        public long getVerifyCostMs() {
            return verifyCostMs;
        }
    }
}
