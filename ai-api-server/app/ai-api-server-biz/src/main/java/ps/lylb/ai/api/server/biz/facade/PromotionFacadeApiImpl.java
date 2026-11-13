package ps.lylb.ai.api.server.biz.facade;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import ps.lylb.ai.api.server.biz.service.PromotionBizService;
import ps.lylb.ai.api.server.facade.PromotionFacadeApi;
import ps.lylb.ai.api.server.facade.dto.*;
import ps.lylb.ai.api.server.facade.vo.BuyGiftVO;
import ps.lylb.ai.api.server.facade.vo.GetPromotionItemsVO;
import ps.lylb.ai.api.server.facade.vo.GetPromotionNamesVO;
import ps.lylb.ai.api.server.facade.vo.GetPromotionTimeIntervalsVO;
import ps.lylb.ai.api.server.util.Result;

import javax.annotation.Resource;
import javax.validation.Valid;

/**
 * @author: Chen
 * @date: 2026/4/21
 */
@Slf4j
@RestController
public class PromotionFacadeApiImpl implements PromotionFacadeApi {

    @Resource
    private PromotionBizService promotionBizService;

    @Override
    public ResponseEntity<BuyGiftVO> getBuyGiftByPromotionId(@Valid @RequestBody BuyGiftDTO dto) {
        return Result.success(promotionBizService.getBuyGiftByPromotionId(dto.getPromotionId()));
    }

    @Override
    public ResponseEntity<GetPromotionNamesVO> getPromotionNamesByStoreNo(@Valid @RequestBody GetPromotionNamesDTO dto) {
        return Result.success(promotionBizService.getPromotionNamesByStoreNo(dto));
    }

    @Override
    public ResponseEntity<GetPromotionItemsVO> getPromotionItemsByPromotionNames(@Valid @RequestBody GetPromotionItemsDTO dto) {
        return Result.success(promotionBizService.getPromotionItemsByPromotionNames(dto));
    }

    @Override
    public ResponseEntity<GetPromotionItemsVO> getPromotionItemsByItemCode(@Valid @RequestBody GetPromotionItemsByItemCodeDTO dto) {
        return Result.success(promotionBizService.getPromotionItemsByItemCode(dto));
    }

    @Override
    public ResponseEntity<GetPromotionItemsVO> getPromotionItemsByPromotionIds(@Valid @RequestBody GetPromotionItemsByPromotionIdsDTO dto) {
        return Result.success(promotionBizService.getPromotionItemsByPromotionIds(dto));
    }

    @Override
    public ResponseEntity<GetPromotionTimeIntervalsVO> getPromotionTimeIntervalsByPromotionIds(@Valid @RequestBody GetPromotionTimeIntervalsByPromotionIdsDTO dto) {
        return Result.success(promotionBizService.getPromotionTimeIntervalsByPromotionIds(dto));
    }

}
