package ps.lylb.ai.guide.dal.dataobject;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import ps.lylb.ai.guide.model.BaseDO;

/**
 * 分级路由规则 DO（热生效，first-match-wins）
 * 表: ews_ai_route_rule
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ews_ai_route_rule")
public class RouteRuleDO extends BaseDO {

    /** 规则名称 */
    @TableField("rule_name")
    private String ruleName;

    /** 匹配类型: INTENT/SLOT/KEYWORD */
    @TableField("match_type")
    private String matchType;

    /** 匹配值(意图编码/槽位条件/正则关键词) */
    @TableField("match_value")
    private String matchValue;

    /** 目标分级: A/B/C */
    @TableField("target_grade")
    private String targetGrade;

    /** 优先级,大者优先,先命中先生效 */
    @TableField("priority")
    private Integer priority;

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
