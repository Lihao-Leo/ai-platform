package ps.lylb.ai.api.server.biz.facade;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import ps.lylb.ai.api.server.facade.dto.*;
import ps.lylb.ai.api.server.ApplicationTest;
import ps.lylb.ai.api.server.facade.vo.BuyGiftVO;
import ps.lylb.ai.api.server.facade.vo.GetPromotionItemsVO;
import ps.lylb.ai.api.server.facade.vo.GetPromotionNamesVO;
import ps.lylb.ai.api.server.facade.vo.GetPromotionTimeIntervalsVO;

import javax.annotation.Resource;
import java.util.Arrays;
import java.util.Collections;

/**
 * @author: Chen
 * @date: 2026/4/22
 */
@Slf4j
@RequiredArgsConstructor
public class PromotionFacadeApiTest extends ApplicationTest {

    @Resource
    private PromotionFacadeApiImpl promotionFacadeApiImpl;

    private static final String STORE_NO = "9972717606";

    @Test
    public void testGetBuyGiftByPromotionId() {
        BuyGiftDTO dto = new BuyGiftDTO();
        dto.setPromotionId("123");
        ResponseEntity<BuyGiftVO> response = promotionFacadeApiImpl.getBuyGiftByPromotionId(dto);
        print(response);
    }

    @Test
    public void testGetPromotionNamesByStoreNo() {
        GetPromotionNamesDTO dto = new GetPromotionNamesDTO();
        dto.setStoreNo(STORE_NO);
        ResponseEntity<GetPromotionNamesVO> response = promotionFacadeApiImpl.getPromotionNamesByStoreNo(dto);
        print(response);
    }

    @Test
    public void testGetPromotionItemsByPromotionNames() {
        GetPromotionItemsDTO dto = new GetPromotionItemsDTO();
        dto.setPromotionNames("满减活动,折扣活动");
        dto.setStoreNo(STORE_NO);
        dto.setNum(5);
        ResponseEntity<GetPromotionItemsVO> response = promotionFacadeApiImpl.getPromotionItemsByPromotionNames(dto);
        print(response);
    }

    @Test
    public void testGetPromotionItemsByItemCode() {
        GetPromotionItemsByItemCodeDTO dto = new GetPromotionItemsByItemCodeDTO();
        dto.setItemCode("10001");
        dto.setStoreNo(STORE_NO);
        dto.setNum(5);
        ResponseEntity<GetPromotionItemsVO> response = promotionFacadeApiImpl.getPromotionItemsByItemCode(dto);
        print(response);
    }

    @Test
    public void testGetPromotionItemsByPromotionIds() {
        GetPromotionItemsByPromotionIdsDTO dto = new GetPromotionItemsByPromotionIdsDTO();
        dto.setPromotionIds("P001,P002,P003");
        dto.setStoreNo(STORE_NO);
        dto.setNum(5);
        ResponseEntity<GetPromotionItemsVO> response = promotionFacadeApiImpl.getPromotionItemsByPromotionIds(dto);
        print(response);
    }

    @Test
    public void testGetPromotionItemsByPromotionIdsWithList() {
        GetPromotionItemsByPromotionIdsDTO dto = new GetPromotionItemsByPromotionIdsDTO();
        dto.setPromotionIds(Arrays.asList("P001", "P002", "P003"));
        dto.setStoreNo(STORE_NO);
        dto.setNum(5);
        ResponseEntity<GetPromotionItemsVO> response = promotionFacadeApiImpl.getPromotionItemsByPromotionIds(dto);
        print(response);
    }

    @Test
    public void testGetPromotionTimeIntervalsByPromotionIds() {
        GetPromotionTimeIntervalsByPromotionIdsDTO dto = new GetPromotionTimeIntervalsByPromotionIdsDTO();
        dto.setPromotionIds("P001,P002,P003");
        dto.setStoreNo(STORE_NO);
        ResponseEntity<GetPromotionTimeIntervalsVO> response = promotionFacadeApiImpl.getPromotionTimeIntervalsByPromotionIds(dto);
        print(response);
    }

    @Test
    public void testGetPromotionTimeIntervalsByPromotionIdsWithList() {
        GetPromotionTimeIntervalsByPromotionIdsDTO dto = new GetPromotionTimeIntervalsByPromotionIdsDTO();
        dto.setPromotionIds(Arrays.asList("P001", "P002", "P003"));
        dto.setStoreNo(STORE_NO);
        ResponseEntity<GetPromotionTimeIntervalsVO> response = promotionFacadeApiImpl.getPromotionTimeIntervalsByPromotionIds(dto);
        print(response);
    }

    @Test
    public void testGetPromotionItemsByPromotionNamesEmpty() {
        GetPromotionItemsDTO dto = new GetPromotionItemsDTO();
        dto.setPromotionNames(Collections.emptyList());
        dto.setStoreNo(STORE_NO);
        dto.setNum(5);
        ResponseEntity<GetPromotionItemsVO> response = promotionFacadeApiImpl.getPromotionItemsByPromotionNames(dto);
        print(response);
    }

}
