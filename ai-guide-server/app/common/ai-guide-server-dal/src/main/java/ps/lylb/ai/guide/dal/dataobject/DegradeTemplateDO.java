package ps.lylb.ai.guide.dal.dataobject;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import ps.lylb.ai.guide.model.BaseDO;

/**
 * 降级话术模板 DO（含锁定段）
 * 表: ews_ai_degrade_template
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ews_ai_degrade_template")
public class DegradeTemplateDO extends BaseDO {

    /** 模板编码 */
    @TableField("template_code")
    private String templateCode;

    /** 模板名称 */
    @TableField("template_name")
    private String templateName;

    /** 使用场景: L1_GENERATE/L2_VERIFY/L3_BREAKER/L4_RETRIEVE/FACT_CARD/HANDOFF/DISCLAIMER/SENSITIVE_REFUSE */
    @TableField("scene")
    private String scene;

    /** 模板内容,支持${title}/${price}等占位符 */
    @TableField("content")
    private String content;

    /** 是否锁定段: 0-否 1-是(运营不可删改) */
    @TableField("locked")
    private Integer locked;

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
