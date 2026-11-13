package ps.lylb.ai.api.server.biz.service;

import ps.lylb.ai.api.server.facade.dto.GetStoreListByCodesDTO;
import ps.lylb.ai.api.server.facade.vo.GetStoreListByCodesVO;

/**
 * 门店信息业务服务。
 *
 * @author: Leo
 * @date: 2026/7/17
 */
public interface StoreBizService {

    /**
     * 按门店号列表批量查询门店信息（内部代理 partner 开放平台）。
     *
     * @param dto 请求参数
     * @return 门店信息列表
     */
    GetStoreListByCodesVO getStoreListByCodes(GetStoreListByCodesDTO dto);
}
