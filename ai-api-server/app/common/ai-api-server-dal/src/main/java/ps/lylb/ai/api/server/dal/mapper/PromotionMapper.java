package ps.lylb.ai.api.server.dal.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import ps.lylb.ai.api.server.dal.result.BuyGiftItem;
import ps.lylb.ai.api.server.dal.result.Product;
import ps.lylb.ai.api.server.dal.result.Promotion;
import ps.lylb.ai.api.server.dal.result.PromotionTimeIntervals;

import java.util.List;
import java.util.Set;

/**
 * 活动信息Mapper
 *
 * @author: Chen
 * @date: 2026/4/21
 */
public interface PromotionMapper extends BaseMapper<Promotion> {

    /**
     * 根据促销活动ID查询买赠商品信息列表
     *
     * @param promotionId 促销活动ID
     * @return 买赠商品信息列表
     */
    List<BuyGiftItem> selectBuyGiftByPromotionId(@Param("promotionId") String promotionId);

    /**
     * 根据店铺号查询包含的活动ID列表
     * 匹配规则: store_codes包含店铺号 或者 store_codes='0'
     * 通用筛选: start_time <= now() AND end_time >= now() AND delete_mark = 0 AND suspended = 0
     * 并且关联tag表查询 activity_status = 1
     *
     * @param storeNo 店铺号
     * @return 活动ID列表
     */
    List<String> selectIncludePromotionIdsByStoreNo(@Param("storeNo") String storeNo);

    /**
     * 根据店铺号查询排除的活动ID列表
     * 匹配规则: exclude_store_codes包含店铺号
     * 通用筛选: start_time <= now() AND end_time >= now() AND delete_mark = 0 AND suspended = 1
     *
     * @param storeNo 店铺号
     * @return 活动ID列表
     */
    List<String> selectExcludePromotionIdsByStoreNo(@Param("storeNo") String storeNo);

    /**
     * 根据活动ID列表查询活动名称列表
     *
     * @param promotionIds 活动ID列表
     * @return 活动名称列表
     */
    List<String> selectPromotionNamesByIds(@Param("promotionIds") Set<String> promotionIds);

    /**
     * 根据活动名称列表查询活动ID列表（模糊匹配）
     *
     * @param promotionNames 活动名称列表
     * @return 活动ID列表
     */
    List<String> selectPromotionIdsByNames(@Param("promotionNames") List<String> promotionNames);

    /**
     * 根据活动ID列表和店铺号查询商品ID列表
     * 筛选条件: store_codes包含店铺号 或 store_codes='0'
     * start_time <= now() AND end_time >= now()
     * delete_mark = 0 AND suspended = 0
     * activity_status = 1
     * item_ids is not null AND item_ids != ''
     *
     * @param promotionIds 活动ID列表
     * @param storeNo      店铺号
     * @return 商品ID列表
     */
    List<String> selectItemIdsByPromotionIdsAndStoreNo(@Param("promotionIds") List<String> promotionIds,
                                                       @Param("storeNo") String storeNo);

    /**
     * 根据商品ID列表查询商品信息
     *
     * @param itemIds 商品ID列表
     * @return 商品信息列表
     */
    List<Product> selectProductInfosByIds(@Param("itemIds") List<String> itemIds);

    /**
     * 根据商品编码查询活动ID列表
     * 匹配规则: item_ids包含商品编码
     *
     * @param itemCode 商品编码
     * @return 活动ID列表
     */
    List<String> selectPromotionIdsByItemCode(@Param("itemCode") String itemCode);

    /**
     * 根据活动ID列表和店铺号查询活动时间区间
     * 筛选条件: store_codes包含店铺号 或 store_codes='0'
     *           delete_mark = 0 AND suspended = 0
     *           activity_status = 1
     *
     * @param promotionIds 活动ID列表
     * @param storeNo      店铺号
     * @return 活动时间信息列表
     */
    List<PromotionTimeIntervals> selectPromotionTimeIntervalsByPromotionIdsAndStoreNo(
            @Param("promotionIds") List<String> promotionIds,
            @Param("storeNo") String storeNo);

}
