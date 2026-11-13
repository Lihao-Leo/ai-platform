package ps.lylb.ai.guide.model.facts;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * facts 包（L3.5 产出，注入 Dify 的唯一事实来源）
 * - answerGround：唯一事实来源，锁定段，运营不可删改
 * - forbiddenTopics：绝对禁提话题
 * - excluded：不得出现的商品/活动
 * - disclaimer：必附免责声明
 */
@Data
public class FactsPackage implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 核验批次ID */
    private String verifyBatchId;

    /** 存活事实条目（已剔除下架/不在本店/已结束） */
    private List<FactItem> items = new ArrayList<>();

    /** 被剔除候选 */
    private List<ExcludedItem> excluded = new ArrayList<>();

    /** 禁提话题（如"价格"、"库存"、"活动截止时间"） */
    private List<String> forbiddenTopics = new ArrayList<>();

    /** 免责声明（来自降级模板表 scene=DISCLAIMER，锁定段） */
    private String disclaimer;

    /** answer_ground：由存活 facts 渲染的事实清单文本（唯一事实来源，锁定段） */
    private String answerGround;

    /** 存活数量 */
    private Integer aliveCount;

    /** 生成时剩余 deadline(ms) */
    private Long deadlineRemainingMs;

    public void addItem(FactItem item) {
        this.items.add(item);
    }

    public void addExcluded(ExcludedItem item) {
        this.excluded.add(item);
    }
}
