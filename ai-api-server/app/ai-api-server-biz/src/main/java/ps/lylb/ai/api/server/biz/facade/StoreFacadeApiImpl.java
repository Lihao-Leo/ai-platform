package ps.lylb.ai.api.server.biz.facade;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import ps.lylb.ai.api.server.biz.service.StoreBizService;
import ps.lylb.ai.api.server.facade.StoreFacadeApi;
import ps.lylb.ai.api.server.facade.dto.GetStoreListByCodesDTO;
import ps.lylb.ai.api.server.facade.vo.GetStoreListByCodesVO;
import ps.lylb.ai.api.server.util.Result;

import javax.annotation.Resource;
import javax.validation.Valid;

/**
 * 门店信息对外接口实现。
 *
 * @author: Leo
 * @date: 2026/7/17
 */
@Slf4j
@RestController
public class StoreFacadeApiImpl implements StoreFacadeApi {

    @Resource
    private StoreBizService storeBizService;

    @Override
    public ResponseEntity<GetStoreListByCodesVO> getStoreListByCodes(@Valid @RequestBody GetStoreListByCodesDTO dto) {
        return Result.success(storeBizService.getStoreListByCodes(dto));
    }
}
