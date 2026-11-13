package ps.lylb.ai.api.server.facade;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import ps.lylb.ai.api.server.facade.dto.GetStoreListByCodesDTO;
import ps.lylb.ai.api.server.facade.vo.GetStoreListByCodesVO;

import javax.validation.Valid;

/**
 * 门店信息对外接口
 *
 * @author: Leo
 * @date: 2026/7/17
 */
public interface StoreFacadeApi {

    /**
     * 根据门店号列表批量查询门店信息。
     * <p>
     * 内部代理 partner 开放平台 getStoreListByCodes，数据透传上游。
     *
     * @param dto 请求参数
     * @return 门店信息列表
     */
    @PostMapping("/keep/api/chat/getStoreListByCodes")
    ResponseEntity<GetStoreListByCodesVO> getStoreListByCodes(@Valid @RequestBody GetStoreListByCodesDTO dto);
}
