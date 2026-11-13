package ps.lylb.ai.guide.service.faq;

import ps.lylb.ai.guide.model.request.admin.FaqCreateRequest;
import ps.lylb.ai.guide.model.request.admin.FaqPageRequest;
import ps.lylb.ai.guide.model.request.admin.FaqUpdateRequest;
import ps.lylb.ai.guide.model.response.FaqVO;
import ps.lylb.ai.guide.util.PageResponse;

/**
 * FAQ 服务（A 类直答：FAQ 缓存/模板直出，不走 LLM）
 * 模板与知识版本绑定，知识更新即失效
 */
public interface FaqService {

    Long create(FaqCreateRequest request);

    void update(FaqUpdateRequest request);

    void deleteById(Long id);

    FaqVO getById(Long id);

    PageResponse<FaqVO> page(FaqPageRequest request);

    /**
     * A 类快问快答匹配（L1 阶段 ≤5ms）
     *
     * @param content   用户问题
     * @param storeCode 门店编码（本店优先，其次全门店通用）
     * @return 命中的 FAQ，未命中返回 null
     */
    FaqVO match(String content, String storeCode);

    /**
     * 归一化问题文本（去标点/空白/全半角/小写）
     */
    String normalize(String content);

    /**
     * 问题哈希：md5(归一化问题|)（门店维度由查询条件过滤，保证通用 FAQ 可命中）
     */
    String hash(String normalizedContent);
}
