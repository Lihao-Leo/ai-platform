package ps.lylb.ai.guide.dal.dataobject;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import ps.lylb.ai.guide.model.BaseDO;

import java.time.LocalDateTime;

/**
 * FAQ 缓存 DO（A 类直答，不走 LLM）
 * 表: ews_ai_faq_cache
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ews_ai_faq_cache")
public class FaqCacheDO extends BaseDO {

    /** 标准问题 */
    @TableField("question")
    private String question;

    /** 归一化问题(去标点/空白/全半角) */
    @TableField("normalized_question")
    private String normalizedQuestion;

    /** 问题哈希(md5(归一化问题|门店号)) */
    @TableField("question_hash")
    private String questionHash;

    /** 标准答案(模板直出,不走LLM) */
    @TableField("answer")
    private String answer;

    /** 关联意图编码 */
    @TableField("intent_code")
    private String intentCode;

    /** 门店号,空为全门店通用 */
    @TableField("store_code")
    private String storeCode;

    /** 累计命中次数 */
    @TableField("hit_count")
    private Integer hitCount;

    /** 最近命中时间 */
    @TableField("last_hit_time")
    private LocalDateTime lastHitTime;

    /** 启用: 0-禁用 1-启用 */
    @TableField("enabled")
    private Integer enabled;

    /** 逻辑删除 0-正常 1-删除 */
    @TableField("is_deleted")
    @TableLogic
    private Integer isDeleted;
}
