package ps.lylb.ai.api.server.facade;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import ps.lylb.ai.api.server.facade.dto.*;
import ps.lylb.ai.api.server.facade.vo.BuyGiftVO;
import ps.lylb.ai.api.server.facade.vo.GetPromotionItemsVO;
import ps.lylb.ai.api.server.facade.vo.GetPromotionNamesVO;
import ps.lylb.ai.api.server.facade.vo.GetPromotionTimeIntervalsVO;

import javax.validation.Valid;

/**
 * @author: Chen
 * @date: 2026/4/21
 */
public interface PromotionFacadeApi {

    /**
     * 根据促销ID获取买赠商品集合
     *
     * @param dto 请求参数
     * @return 买赠商品集合
     */
    @PostMapping("/keep/api/chat/getBuyGiftByPromotionId")
    ResponseEntity<BuyGiftVO> getBuyGiftByPromotionId(@Valid @RequestBody BuyGiftDTO dto);

    /**
     * 根据店铺号获取活动名称列表
     *
     * @param dto 请求参数
     * @return 活动名称列表
     */
    @PostMapping("/keep/api/chat/getPromotionNamesByStoreNo")
    ResponseEntity<GetPromotionNamesVO> getPromotionNamesByStoreNo(@Valid @RequestBody GetPromotionNamesDTO dto);

    /**
     * 根据活动名称获取商品列表
     *
     * @param dto 请求参数
     * @return 商品列表
     */
    @PostMapping("/keep/api/chat/getPromotionItemsByPromotionNames")
    ResponseEntity<GetPromotionItemsVO> getPromotionItemsByPromotionNames(@Valid @RequestBody GetPromotionItemsDTO dto);

    /**
     * 根据商品编码获取活动商品列表
     *
     * @param dto 请求参数
     * @return 商品列表
     */
    @PostMapping("/keep/api/chat/getPromotionItemsByItemCode")
    ResponseEntity<GetPromotionItemsVO> getPromotionItemsByItemCode(@Valid @RequestBody GetPromotionItemsByItemCodeDTO dto);

    /**
     * 根据活动ID列表获取商品列表
     *
     * @param dto 请求参数
     * @return 商品列表
     */
    @PostMapping("/keep/api/chat/getPromotionItemsByPromotionIds")
    ResponseEntity<GetPromotionItemsVO> getPromotionItemsByPromotionIds(@Valid @RequestBody GetPromotionItemsByPromotionIdsDTO dto);

    /**
     * 根据活动ID列表获取活动时间区间
     *
     * @param dto 请求参数
     * @return 活动时间区间列表
     */
    @PostMapping("/keep/api/chat/getPromotionTimeIntervalsByPromotionIds")
    ResponseEntity<GetPromotionTimeIntervalsVO> getPromotionTimeIntervalsByPromotionIds(@Valid @RequestBody GetPromotionTimeIntervalsByPromotionIdsDTO dto);

}
