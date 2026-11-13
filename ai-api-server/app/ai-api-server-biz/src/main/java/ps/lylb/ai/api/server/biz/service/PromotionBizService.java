package ps.lylb.ai.api.server.biz.service;

import ps.lylb.ai.api.server.facade.dto.*;
import ps.lylb.ai.api.server.facade.vo.BuyGiftVO;
import ps.lylb.ai.api.server.facade.vo.GetPromotionItemsVO;
import ps.lylb.ai.api.server.facade.vo.GetPromotionNamesVO;
import ps.lylb.ai.api.server.facade.vo.GetPromotionTimeIntervalsVO;

/**
 * @author: Chen
 * @date: 2026/4/21
 */
public interface PromotionBizService {

    BuyGiftVO getBuyGiftByPromotionId(String promotionId);

    /**
     * 根据店铺号获取活动名称列表
     * 1. 匹配的活动: store_codes包含店铺号 或 store_codes='0'
     * 2. 不匹配的活动: exclude_store_codes包含店铺号
     * 3. 结果 = 匹配的活动 - 不匹配的活动
     * 通用筛选条件: start_time, end_time, delete_mark, activity_status, suspended
     *
     * @param dto 请求参数
     * @return 活动名称列表
     */
    GetPromotionNamesVO getPromotionNamesByStoreNo(GetPromotionNamesDTO dto);

    /**
     * 根据活动名称获取商品列表
     * 1. 根据活动名称模糊匹配获取活动ID列表
     * 2. 根据活动ID和店铺号筛选有效活动（包含 - 排除）
     * 3. 获取商品ID列表并查询商品详情
     *
     * @param dto 请求参数
     * @return 商品列表
     */
    GetPromotionItemsVO getPromotionItemsByPromotionNames(GetPromotionItemsDTO dto);

    /**
     * 根据商品编码获取活动商品列表
     * 1. 根据商品编码查询活动ID列表
     * 2. 根据活动ID和店铺号筛选有效活动（包含 - 排除）
     * 3. 获取商品ID列表并查询商品详情
     *
     * @param dto 请求参数
     * @return 商品列表
     */
    GetPromotionItemsVO getPromotionItemsByItemCode(GetPromotionItemsByItemCodeDTO dto);

    /**
     * 根据活动ID列表获取商品列表
     * 1. 解析活动ID列表（支持字符串/列表，支持分隔符分割）
     * 2. 根据活动ID和店铺号筛选有效活动（包含 - 排除）
     * 3. 获取商品ID列表并查询商品详情
     *
     * @param dto 请求参数
     * @return 商品列表
     */
    GetPromotionItemsVO getPromotionItemsByPromotionIds(GetPromotionItemsByPromotionIdsDTO dto);

    /**
     * 根据活动ID列表获取活动时间区间
     * 1. 解析活动ID列表（支持字符串/列表，支持分隔符分割）
     * 2. 根据活动ID和店铺号查询活动时间信息
     *
     * @param dto 请求参数
     * @return 活动时间区间列表
     */
    GetPromotionTimeIntervalsVO getPromotionTimeIntervalsByPromotionIds(GetPromotionTimeIntervalsByPromotionIdsDTO dto);

}
