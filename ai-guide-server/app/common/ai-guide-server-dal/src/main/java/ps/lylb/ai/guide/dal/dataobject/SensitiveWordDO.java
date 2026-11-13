package ps.lylb.ai.guide.dal.dataobject;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import ps.lylb.ai.guide.model.BaseDO;

/**
 * 敏感词配置 DO（运营自助，热生效）
 * 表: ews_ai_sensitive_word
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ews_ai_sensitive_word")
public class SensitiveWordDO extends BaseDO {

    /** 敏感词 */
    @TableField("word")
    private String word;

    /** 词类: POLITICS/PORN/VIOLENCE/GAMBLING/CUSTOM */
    @TableField("category")
    private String category;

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
