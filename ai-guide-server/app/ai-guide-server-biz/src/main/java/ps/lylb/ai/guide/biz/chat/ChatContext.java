package ps.lylb.ai.guide.biz.chat;

import lombok.Data;
import ps.lylb.ai.guide.biz.trace.DeadlineContext;
import ps.lylb.ai.guide.biz.trace.StageTracer;
import ps.lylb.ai.guide.model.enums.DegradeLevelEnum;
import ps.lylb.ai.guide.model.enums.ReplyTypeEnum;
import ps.lylb.ai.guide.model.facts.FactsPackage;
import ps.lylb.ai.guide.model.grade.GradeResult;
import ps.lylb.ai.guide.model.intent.IntentResult;
import ps.lylb.ai.guide.model.intent.SlotResult;
import ps.lylb.ai.guide.model.request.ChatRequest;
import ps.lylb.ai.guide.model.retrieve.Candidate;
import ps.lylb.ai.guide.model.session.SessionContext;
import ps.lylb.ai.guide.util.JsonUtil;

import java.util.ArrayList;
import java.util.List;

/**
 * 请求级链路上下文（L1→L4 全链路状态载体）
 */
@Data
public class ChatContext {

    private ChatRequest request;

    /** 会话状态 */
    private SessionContext session;

    /** L2 意图 */
    private IntentResult intent;

    /** L2 槽位 */
    private SlotResult slots;

    /** 分级结果 */
    private GradeResult grade;

    /** 改写后查询 */
    private String rewrittenQuery;

    /** L3 候选池 */
    private List<Candidate> candidates = new ArrayList<>();

    /** L3.5 facts 包 */
    private FactsPackage factsPackage;

    /** 降级级别（阶梯只升不降） */
    private DegradeLevelEnum degradeLevel = DegradeLevelEnum.L0_NORMAL;

    /** 回复类型 */
    private ReplyTypeEnum replyType = ReplyTypeEnum.TEXT;

    /** 最终回复 */
    private String reply;

    /** FAQ 命中 */
    private boolean hitFaq;

    private Long faqId;

    /** 治理重试次数（R1 例外计数，埋点保证触发率≤5%） */
    private int governorRetryUsed;

    /** deadline 上下文 */
    private DeadlineContext deadline;

    /** stage 埋点 */
    private StageTracer tracer;

    public void escalate(DegradeLevelEnum level) {
        this.degradeLevel = DegradeLevelEnum.max(this.degradeLevel, level);
    }

    /**
     * 槽位快照（会话落库用）
     */
    public String slotsJson() {
        return slots == null ? "" : JsonUtil.toJson(slots);
    }
}
