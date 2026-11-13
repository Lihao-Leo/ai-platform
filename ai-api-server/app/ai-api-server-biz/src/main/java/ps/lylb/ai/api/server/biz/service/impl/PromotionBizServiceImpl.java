package ps.lylb.ai.api.server.biz.service.impl;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import ps.lylb.ai.api.server.biz.service.PromotionBizService;
import ps.lylb.ai.api.server.dal.mapper.PromotionMapper;
import ps.lylb.ai.api.server.dal.result.BuyGiftItem;
import ps.lylb.ai.api.server.dal.result.Product;
import ps.lylb.ai.api.server.dal.result.PromotionTimeIntervals;
import ps.lylb.ai.api.server.facade.dto.*;
import ps.lylb.ai.api.server.facade.vo.*;

import javax.annotation.Resource;
import java.util.*;
import java.util.stream.Collectors;

/**
 * @author: Chen
 * @date: 2026/4/21
 */
@Slf4j
@Service
public class PromotionBizServiceImpl implements PromotionBizService {

    @Resource
    private PromotionMapper promotionMapper;

    @Override
    public BuyGiftVO getBuyGiftByPromotionId(String promotionId) {
        List<BuyGiftItem> buyGiftList = promotionMapper.selectBuyGiftByPromotionId(promotionId);
        BuyGiftVO vo = new BuyGiftVO();
        vo.setBuyItemCodes(buyGiftList.stream().map(BuyGiftItem::getItemCode).collect(Collectors.toList()));
        vo.setBuyItemNames(buyGiftList.stream().map(BuyGiftItem::getItemName).collect(Collectors.toList()));
        return vo;
    }

    @Override
    public GetPromotionNamesVO getPromotionNamesByStoreNo(GetPromotionNamesDTO dto) {
        String storeNo = dto.getStoreNo();
        // 查询包含的活动ID列表
        List<String> includePromotionIds = promotionMapper.selectIncludePromotionIdsByStoreNo(storeNo);
        log.debug("getPromotionNamesByStoreNo: includePromotionIds: {}", includePromotionIds);

        // 查询排除的活动ID列表
        List<String> excludePromotionIds = promotionMapper.selectExcludePromotionIdsByStoreNo(storeNo);
        log.debug("getPromotionNamesByStoreNo: excludePromotionIds: {}", excludePromotionIds);

        // 计算过滤后的活动ID列表：包含的活动 - 排除的活动
        Set<String> filteredPromotionIds = includePromotionIds.stream()
                .filter(id -> !excludePromotionIds.contains(id))
                .collect(Collectors.toSet());
        log.debug("getPromotionNamesByStoreNo: filteredPromotionIds: {}", filteredPromotionIds);

        // 查询活动名称列表
        List<String> promotionNames = Collections.emptyList();
        if (!CollectionUtils.isEmpty(filteredPromotionIds)) {
            promotionNames = promotionMapper.selectPromotionNamesByIds(filteredPromotionIds);
            // 去重
            promotionNames = promotionNames.stream().distinct().collect(Collectors.toList());
        }
        log.debug("getPromotionNamesByStoreNo: promotionNames: {}", promotionNames);

        // 构造响应
        GetPromotionNamesVO vo = new GetPromotionNamesVO();
        vo.setPromotionNames(promotionNames);
        return vo;
    }

    @Override
    public GetPromotionItemsVO getPromotionItemsByPromotionNames(GetPromotionItemsDTO dto) {
        String storeNo = dto.getStoreNo();
        int num = dto.getNum() != null ? dto.getNum() : 5;
        // 解析活动名称列表
        List<String> promotionNames = parsePromotionNames(dto.getPromotionNames());
        log.debug("getPromotionItemsByPromotionNames: promotionNames: {}", promotionNames);

        if (CollectionUtils.isEmpty(promotionNames)) {
            log.info("getPromotionItemsByPromotionNames: no valid promotion names, returning empty result");
            GetPromotionItemsVO vo = new GetPromotionItemsVO();
            vo.setItems(Collections.emptyList());
            return vo;
        }

        // 根据活动名称查询活动ID列表（模糊匹配）
        List<String> promotionIds = promotionMapper.selectPromotionIdsByNames(promotionNames);
        log.debug("getPromotionItemsByPromotionNames: promotionIds: {}", promotionIds);

        if (CollectionUtils.isEmpty(promotionIds)) {
            log.info("getPromotionItemsByPromotionNames: no promotion ids found, returning empty result");
            GetPromotionItemsVO vo = new GetPromotionItemsVO();
            vo.setItems(Collections.emptyList());
            return vo;
        }

        // 查询包含的活动ID列表
        List<String> includePromotionIds = promotionMapper.selectIncludePromotionIdsByStoreNo(storeNo);
        log.debug("getPromotionItemsByPromotionNames: includePromotionIds: {}", includePromotionIds);

        // 查询排除的活动ID列表
        List<String> excludePromotionIds = promotionMapper.selectExcludePromotionIdsByStoreNo(storeNo);
        log.debug("getPromotionItemsByPromotionNames: excludePromotionIds: {}", excludePromotionIds);

        // 计算过滤后的活动ID列表：包含的活动 - 排除的活动
        Set<String> filteredPromotionIds = promotionIds.stream()
                .filter(includePromotionIds::contains)
                .filter(id -> !excludePromotionIds.contains(id))
                .collect(Collectors.toSet());
        log.debug("getPromotionItemsByPromotionNames: filteredPromotionIds: {}", filteredPromotionIds);

        if (CollectionUtils.isEmpty(filteredPromotionIds)) {
            log.info("getPromotionItemsByPromotionNames: no valid promotion ids after filtering, returning empty result");
            GetPromotionItemsVO vo = new GetPromotionItemsVO();
            vo.setItems(Collections.emptyList());
            return vo;
        }

        // 根据过滤后的活动ID和店铺号查询商品ID列表
        List<String> itemIdStrings = promotionMapper.selectItemIdsByPromotionIdsAndStoreNo(
                new ArrayList<>(filteredPromotionIds), storeNo);
        log.debug("getPromotionItemsByPromotionNames: itemIdStrings: {}", itemIdStrings);

        if (CollectionUtils.isEmpty(itemIdStrings)) {
            log.info("getPromotionItemsByPromotionNames: no item ids found, returning empty result");
            GetPromotionItemsVO vo = new GetPromotionItemsVO();
            vo.setItems(Collections.emptyList());
            return vo;
        }

        // 解析商品ID列表（逗号分隔）
        Set<String> itemIds = itemIdStrings.stream()
                .filter(StringUtils::isNotBlank)
                .flatMap(str -> Arrays.stream(str.split(",")))
                .map(String::trim)
                .filter(StringUtils::isNotBlank)
                .collect(Collectors.toSet());
        log.debug("getPromotionItemsByPromotionNames: itemIds: {}", itemIds);

        if (CollectionUtils.isEmpty(itemIds)) {
            log.info("getPromotionItemsByPromotionNames: no valid item ids after parsing, returning empty result");
            GetPromotionItemsVO response = new GetPromotionItemsVO();
            response.setItems(Collections.emptyList());
            return response;
        }

        // 根据商品ID列表查询商品信息
        List<Product> productList = promotionMapper.selectProductInfosByIds(new ArrayList<>(itemIds));
        log.debug("getPromotionItemsByPromotionNames: productList: {}", productList);

        // 转换为 PromotionItemVO 列表
        List<PromotionItemVO> items = productList.stream()
                .map(product -> {
                    PromotionItemVO vo = new PromotionItemVO();
                    vo.setId(product.getId());
                    vo.setBrand(product.getBrand());
                    vo.setItemName(product.getItemName());
                    return vo;
                })
                .filter(vo -> StringUtils.isNotBlank(vo.getId()))
                .limit(num)
                .collect(Collectors.toList());

        // 构造响应
        GetPromotionItemsVO vo = new GetPromotionItemsVO();
        vo.setItems(items);
        return vo;
    }

    @Override
    public GetPromotionItemsVO getPromotionItemsByItemCode(GetPromotionItemsByItemCodeDTO dto) {
        String storeNo = dto.getStoreNo();
        String itemCode = dto.getItemCode();
        int num = dto.getNum() != null ? dto.getNum() : 5;

        // 根据商品编码查询活动ID列表
        List<String> promotionIds = promotionMapper.selectPromotionIdsByItemCode(itemCode);
        log.debug("getPromotionItemsByItemCode: promotionIds: {}", promotionIds);

        if (CollectionUtils.isEmpty(promotionIds)) {
            log.info("getPromotionItemsByItemCode: no promotion ids found, returning empty result");
            GetPromotionItemsVO vo = new GetPromotionItemsVO();
            vo.setItems(Collections.emptyList());
            return vo;
        }

        // 查询包含的活动ID列表
        List<String> includePromotionIds = promotionMapper.selectIncludePromotionIdsByStoreNo(storeNo);
        log.debug("getPromotionItemsByItemCode: includePromotionIds: {}", includePromotionIds);

        // 查询排除的活动ID列表
        List<String> excludePromotionIds = promotionMapper.selectExcludePromotionIdsByStoreNo(storeNo);
        log.debug("getPromotionItemsByItemCode: excludePromotionIds: {}", excludePromotionIds);

        // 计算过滤后的活动ID列表：包含的活动 - 排除的活动
        Set<String> filteredPromotionIds = promotionIds.stream()
                .filter(includePromotionIds::contains)
                .filter(id -> !excludePromotionIds.contains(id))
                .collect(Collectors.toSet());
        log.debug("getPromotionItemsByItemCode: filteredPromotionIds: {}", filteredPromotionIds);

        if (CollectionUtils.isEmpty(filteredPromotionIds)) {
            log.info("getPromotionItemsByItemCode: no valid promotion ids after filtering, returning empty result");
            GetPromotionItemsVO vo = new GetPromotionItemsVO();
            vo.setItems(Collections.emptyList());
            return vo;
        }

        // 根据过滤后的活动ID和店铺号查询商品ID列表
        List<String> itemIdStrings = promotionMapper.selectItemIdsByPromotionIdsAndStoreNo(
                new ArrayList<>(filteredPromotionIds), storeNo);
        log.debug("getPromotionItemsByItemCode: itemIdStrings: {}", itemIdStrings);

        if (CollectionUtils.isEmpty(itemIdStrings)) {
            log.info("getPromotionItemsByItemCode: no item ids found, returning empty result");
            GetPromotionItemsVO vo = new GetPromotionItemsVO();
            vo.setItems(Collections.emptyList());
            return vo;
        }

        // 解析商品ID列表（逗号分隔）
        Set<String> itemIds = itemIdStrings.stream()
                .filter(StringUtils::isNotBlank)
                .flatMap(str -> Arrays.stream(str.split(",")))
                .map(String::trim)
                .filter(StringUtils::isNotBlank)
                .collect(Collectors.toSet());
        log.debug("getPromotionItemsByItemCode: itemIds: {}", itemIds);

        if (CollectionUtils.isEmpty(itemIds)) {
            log.info("getPromotionItemsByItemCode: no valid item ids after parsing, returning empty result");
            GetPromotionItemsVO vo = new GetPromotionItemsVO();
            vo.setItems(Collections.emptyList());
            return vo;
        }

        // 根据商品ID列表查询商品信息
        List<Product> productList = promotionMapper.selectProductInfosByIds(new ArrayList<>(itemIds));
        log.debug("getPromotionItemsByItemCode: productList: {}", productList);

        // 转换为 PromotionItemVO 列表
        List<PromotionItemVO> items = productList.stream()
                .map(product -> {
                    PromotionItemVO vo = new PromotionItemVO();
                    vo.setId(product.getId());
                    vo.setBrand(product.getBrand());
                    vo.setItemName(product.getItemName());
                    return vo;
                })
                .filter(vo -> StringUtils.isNotBlank(vo.getId()))
                .limit(num)
                .collect(Collectors.toList());

        // 构造响应
        GetPromotionItemsVO vo = new GetPromotionItemsVO();
        vo.setItems(items);
        return vo;
    }

    @Override
    public GetPromotionItemsVO getPromotionItemsByPromotionIds(GetPromotionItemsByPromotionIdsDTO dto) {
        String storeNo = dto.getStoreNo();
        int num = dto.getNum() != null ? dto.getNum() : 5;

        // 解析活动ID列表
        List<String> promotionIds = parsePromotionIds(dto.getPromotionIds());
        log.debug("getPromotionItemsByPromotionIds: promotionIds: {}", promotionIds);

        if (CollectionUtils.isEmpty(promotionIds)) {
            log.info("getPromotionItemsByPromotionIds: no valid promotion ids, returning empty result");
            GetPromotionItemsVO vo = new GetPromotionItemsVO();
            vo.setItems(Collections.emptyList());
            return vo;
        }

        // 查询包含的活动ID列表
        List<String> includePromotionIds = promotionMapper.selectIncludePromotionIdsByStoreNo(storeNo);
        log.debug("getPromotionItemsByPromotionIds: includePromotionIds: {}", includePromotionIds);

        // 查询排除的活动ID列表
        List<String> excludePromotionIds = promotionMapper.selectExcludePromotionIdsByStoreNo(storeNo);
        log.debug("getPromotionItemsByPromotionIds: excludePromotionIds: {}", excludePromotionIds);

        // 计算过滤后的活动ID列表：包含的活动 - 排除的活动
        Set<String> filteredPromotionIds = promotionIds.stream()
                .filter(includePromotionIds::contains)
                .filter(id -> !excludePromotionIds.contains(id))
                .collect(Collectors.toSet());
        log.debug("getPromotionItemsByPromotionIds: filteredPromotionIds: {}", filteredPromotionIds);

        if (CollectionUtils.isEmpty(filteredPromotionIds)) {
            log.info("getPromotionItemsByPromotionIds: no valid promotion ids after filtering, returning empty result");
            GetPromotionItemsVO vo = new GetPromotionItemsVO();
            vo.setItems(Collections.emptyList());
            return vo;
        }

        // 根据过滤后的活动ID和店铺号查询商品ID列表
        List<String> itemIdStrings = promotionMapper.selectItemIdsByPromotionIdsAndStoreNo(
                new ArrayList<>(filteredPromotionIds), storeNo);
        log.debug("getPromotionItemsByPromotionIds: itemIdStrings: {}", itemIdStrings);

        if (CollectionUtils.isEmpty(itemIdStrings)) {
            log.info("getPromotionItemsByPromotionIds: no item ids found, returning empty result");
            GetPromotionItemsVO vo = new GetPromotionItemsVO();
            vo.setItems(Collections.emptyList());
            return vo;
        }

        // 解析商品ID列表（逗号分隔）
        Set<String> itemIds = itemIdStrings.stream()
                .filter(StringUtils::isNotBlank)
                .flatMap(str -> Arrays.stream(str.split(",")))
                .map(String::trim)
                .filter(StringUtils::isNotBlank)
                .collect(Collectors.toSet());
        log.debug("getPromotionItemsByPromotionIds: itemIds: {}", itemIds);

        if (CollectionUtils.isEmpty(itemIds)) {
            log.info("getPromotionItemsByPromotionIds: no valid item ids after parsing, returning empty result");
            GetPromotionItemsVO vo = new GetPromotionItemsVO();
            vo.setItems(Collections.emptyList());
            return vo;
        }

        // 根据商品ID列表查询商品信息
        List<Product> productList = promotionMapper.selectProductInfosByIds(new ArrayList<>(itemIds));
        log.debug("getPromotionItemsByPromotionIds: productList: {}", productList);

        // 转换为 PromotionItemVO 列表
        List<PromotionItemVO> items = productList.stream()
                .map(product -> {
                    PromotionItemVO vo = new PromotionItemVO();
                    vo.setId(product.getId());
                    vo.setBrand(product.getBrand());
                    vo.setItemName(product.getItemName());
                    return vo;
                })
                .filter(vo -> StringUtils.isNotBlank(vo.getId()))
                .limit(num)
                .collect(Collectors.toList());

        // 构造响应
        GetPromotionItemsVO vo = new GetPromotionItemsVO();
        vo.setItems(items);
        return vo;
    }

    @Override
    public GetPromotionTimeIntervalsVO getPromotionTimeIntervalsByPromotionIds(GetPromotionTimeIntervalsByPromotionIdsDTO dto) {
        String storeNo = dto.getStoreNo();
        // 解析活动ID列表
        List<String> promotionIds = parsePromotionIds(dto.getPromotionIds());
        log.debug("getPromotionTimeIntervalsByPromotionIds: promotionIds: {}", promotionIds);

        if (CollectionUtils.isEmpty(promotionIds)) {
            log.info("getPromotionTimeIntervalsByPromotionIds: no valid promotion ids, returning empty result");
            GetPromotionTimeIntervalsVO vo = new GetPromotionTimeIntervalsVO();
            vo.setPromotionTimeIntervals(Collections.emptyList());
            return vo;
        }

        // 根据活动ID和店铺号查询活动时间信息
        List<PromotionTimeIntervals> intervalsList = promotionMapper.selectPromotionTimeIntervalsByPromotionIdsAndStoreNo(
                promotionIds, storeNo);
        log.debug("getPromotionTimeIntervalsByPromotionIds: promotionTimeMaps: {}", intervalsList);

        // 转换为 PromotionTimeIntervalVO 列表
        List<PromotionTimeIntervalVO> promotionTimeIntervals = intervalsList.stream()
                .map(pti -> {
                    PromotionTimeIntervalVO vo = new PromotionTimeIntervalVO();
                    vo.setPromotionId(pti.getPromotionId());
                    vo.setPromotionStartTime(pti.getPromotionStartTime());
                    vo.setPromotionEndTime(pti.getPromotionEndTime());
                    return vo;
                })
                .filter(vo -> StringUtils.isNotBlank(vo.getPromotionId()))
                .collect(Collectors.toList());

        // 构造响应
        GetPromotionTimeIntervalsVO vo = new GetPromotionTimeIntervalsVO();
        vo.setPromotionTimeIntervals(promotionTimeIntervals);
        return vo;
    }

    /**
     * 解析活动ID列表
     * 支持字符串（用分隔符分割）或列表
     *
     * @param promotionIds 活动ID（String 或 List<String>）
     * @return 活动ID列表
     */
    private List<String> parsePromotionIds(Object promotionIds) {
        if (promotionIds == null) {
            return Collections.emptyList();
        }

        if (promotionIds instanceof List) {
            @SuppressWarnings("unchecked")
            List<String> list = (List<String>) promotionIds;
            return list.stream()
                    .map(String::trim)
                    .filter(StringUtils::isNotBlank)
                    .collect(Collectors.toList());
        }

        if (promotionIds instanceof String) {
            String str = (String) promotionIds;
            return splitString(str);
        }

        log.error("parsePromotionIds: unsupported promotionIds type: {}", promotionIds.getClass());
        return Collections.emptyList();
    }

    /**
     * 解析活动名称列表
     * 支持字符串（用分隔符分割）或列表
     *
     * @param promotionNames 活动名称（String 或 List<String>）
     * @return 活动名称列表
     */
    private List<String> parsePromotionNames(Object promotionNames) {
        if (promotionNames == null) {
            return Collections.emptyList();
        }

        if (promotionNames instanceof List) {
            @SuppressWarnings("unchecked")
            List<String> list = (List<String>) promotionNames;
            return list.stream()
                    .map(String::trim)
                    .filter(StringUtils::isNotBlank)
                    .collect(Collectors.toList());
        }

        if (promotionNames instanceof String) {
            String str = (String) promotionNames;
            return splitString(str);
        }

        log.error("parsePromotionNames: unsupported promotionNames type: {}", promotionNames.getClass());
        return Collections.emptyList();
    }

    /**
     * 支持的分隔符
     */
    private static final String[] SPLITTERS = {",", "，", ";", "；"};

    /**
     * 分割字符串
     */
    private List<String> splitString(String input) {
        if (StringUtils.isBlank(input)) {
            return Collections.emptyList();
        }
        for (String splitter : SPLITTERS) {
            if (input.contains(splitter)) {
                return Arrays.stream(input.split(splitter))
                        .map(String::trim)
                        .filter(StringUtils::isNotBlank)
                        .collect(Collectors.toList());
            }
        }
        return Collections.singletonList(input.trim());
    }

}
