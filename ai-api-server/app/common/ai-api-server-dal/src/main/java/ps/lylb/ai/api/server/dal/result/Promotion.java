package ps.lylb.ai.api.server.dal.result;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import lombok.Data;

import java.io.Serializable;

/**
 * 活动信息实体
 * 对应表: itf_wdc2llmfm_ods_dm_promotion
 *
 * @author: Chen
 * @date: 2026/4/21
 */
@Data
public class Promotion implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 活动ID字符串
     */
    @TableId(value = "promotion_id_str", type = IdType.INPUT)
    private String promotionIdStr;

    /**
     * 活动名称
     */
    @TableField("promotion_name")
    private String promotionName;

    /**
     * 店铺编码（包含的活动店铺）
     */
    @TableField("store_codes")
    private String storeCodes;

    /**
     * 排除的店铺编码
     */
    @TableField("exclude_store_codes")
    private String excludeStoreCodes;

    /**
     * 开始时间
     */
    @TableField("start_time")
    private String startTime;

    /**
     * 结束时间
     */
    @TableField("end_time")
    private String endTime;

    /**
     * 删除标记
     */
    @TableField("delete_mark")
    private Integer deleteMark;

    /**
     * 是否暂停
     */
    @TableField("suspended")
    private Integer suspended;

    /**
     * 商品ID列表（逗号分隔）
     */
    @TableField("item_ids")
    private String itemIds;
}
