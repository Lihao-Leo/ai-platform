package ps.lylb.ai.guide.dal.dataobject;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import ps.lylb.ai.guide.model.BaseDO;

/**
 * 意图配置 DO（L2 数据驱动：类目定义/触发词典/默认分级全部配置化）
 * 表: ews_ai_intent_config
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ews_ai_intent_config")
public class IntentConfigDO extends BaseDO {

    /** 意图编码 */
    @TableField("intent_code")
    private String intentCode;

    /** 意图名称 */
    @TableField("intent_name")
    private String intentName;

    /** 命中词典(分号分隔) */
    @TableField("keywords")
    private String keywords;

    /** 匹配优先级,大者优先 */
    @TableField("priority")
    private Integer priority;

    /** 默认分级: A/B/C */
    @TableField("default_grade")
    private String defaultGrade;

    /** 是否需检索: 0-否 1-是 */
    @TableField("search_required")
    private Integer searchRequired;

    /** 是否需核验: 0-否 1-是 */
    @TableField("verify_required")
    private Integer verifyRequired;

    /** 启用: 0-禁用 1-启用 */
    @TableField("enabled")
    private Integer enabled;

    /** 备注 */
    @TableField("remark")
    private String remark;

    /** 逻辑删除 0-正常 1-删除 */
    @TableField("is_deleted")
    @TableLogic
    private Integer isDeleted;
}
