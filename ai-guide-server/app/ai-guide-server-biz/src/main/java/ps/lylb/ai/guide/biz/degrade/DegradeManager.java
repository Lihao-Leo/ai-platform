package ps.lylb.ai.guide.biz.degrade;

import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import ps.lylb.ai.guide.model.enums.DegradeLevelEnum;

/**
 * 降级阶梯管理（单请求内状态机，只升不降）
 * L0 正常 → L1 生成降级（模板话术）→ L2 核验降级（少说）→ L3 核验熔断（转交接，禁生成）
 * → L4 检索降级（FAQ 兜底）→ L5 全链路降级（转人工）
 * 红线：降级只影响"说得少不少"，永不影响"说得对不对"
 */
@Slf4j
@Getter
public class DegradeManager {

    private volatile DegradeLevelEnum current = DegradeLevelEnum.L0_NORMAL;

    /**
     * 升级降级级别（只升不降）
     */
    public void escalate(DegradeLevelEnum target) {
        DegradeLevelEnum before = current;
        current = DegradeLevelEnum.max(current, target);
        if (before != current) {
            log.warn("降级升级: {} -> {} ({})", before.getCode(), current.getCode(), current.getDesc());
        }
    }

    /**
     * 是否允许 L4 生成（L3 及以上禁止生成，转交接/人工）
     */
    public boolean isGenerationAllowed() {
        return current.ordinal() < DegradeLevelEnum.L3_VERIFY_BREAKER.ordinal();
    }

    /**
     * 是否允许谈动态事实（L2 及以上少说：禁谈价格库存）
     */
    public boolean isFactTalkAllowed() {
        return current.ordinal() < DegradeLevelEnum.L2_VERIFY_DEGRADE.ordinal();
    }
}
