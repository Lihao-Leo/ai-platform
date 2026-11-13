package ps.lylb.ai.knowledge.model.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * KO（知识对象）元数据
 * 由 metadata_template_json 按行渲染；双层落库（Dify segment metadata + chunk_mapping.metadata_json），
 * 并作为 Milvus v2 过滤专用标量字段的来源（R3 半静态层：仅作检索期保守粗过滤，禁止进入可生成文本作为事实依据）
 */
@Data
public class KoMetadata implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 品牌编码 */
    private String brand;

    /** 品牌名称 */
    private String brandName;

    /** 类目路径 */
    private String category;

    /** 适用门店范围（CSV；"*"=全部门店） */
    private String storeScope;

    /** 时效窗口（如 "2026-09-01 00:00:00~2026-09-30 23:59:59"） */
    private String effectiveWindow;

    /** 状态（枚举校验白名单外仅告警不阻断） */
    private String status;

    /** 适用人群标签（CSV） */
    private String audienceTags;

    /** 知识来源类型：product/promotion/trial_report/cs_knowledge/sku/activity */
    private String sourceType;
}
