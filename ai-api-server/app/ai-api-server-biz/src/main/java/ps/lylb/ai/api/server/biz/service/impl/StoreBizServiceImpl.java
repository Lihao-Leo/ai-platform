package ps.lylb.ai.api.server.biz.service.impl;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import ps.lylb.ai.api.server.biz.service.StoreBizService;
import ps.lylb.ai.api.server.facade.dto.GetStoreListByCodesDTO;
import ps.lylb.ai.api.server.facade.vo.GetStoreListByCodesVO;
import ps.lylb.ai.api.server.integration.partner.PartnerOpenapiClient;

import javax.annotation.Resource;
import java.util.List;
import java.util.Map;

/**
 * 门店信息业务服务实现：调用 partner 开放平台并透传结果。
 *
 * @author: Leo
 * @date: 2026/7/17
 */
@Slf4j
@Service
public class StoreBizServiceImpl implements StoreBizService {

    @Resource
    private PartnerOpenapiClient partnerOpenapiClient;

    @Override
    public GetStoreListByCodesVO getStoreListByCodes(GetStoreListByCodesDTO dto) {
        List<Map<String, Object>> data = partnerOpenapiClient.getStoreListByCodes(dto.getStoreNos());
        GetStoreListByCodesVO vo = new GetStoreListByCodesVO();
        vo.setData(data);
        return vo;
    }
}
