package ps.lylb.ai.knowledge.service.impl;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import ps.lylb.ai.knowledge.dal.dataobject.KnowledgeConfigDO;
import ps.lylb.ai.knowledge.dal.mapper.KnowledgeConfigMapper;
import ps.lylb.ai.knowledge.model.enums.ChunkMode;
import ps.lylb.ai.knowledge.model.enums.IndexingTechnique;
import ps.lylb.ai.knowledge.model.enums.RetrievalMethod;
import ps.lylb.ai.knowledge.model.request.KnowledgeConfigCreateRequest;
import ps.lylb.ai.knowledge.model.request.KnowledgeConfigPageRequest;
import ps.lylb.ai.knowledge.model.request.KnowledgeConfigUpdateRequest;
import ps.lylb.ai.knowledge.model.vo.KnowledgeConfigVO;
import ps.lylb.ai.knowledge.service.KnowledgeConfigService;
import ps.lylb.ai.knowledge.util.BeanHelper;
import ps.lylb.ai.knowledge.util.BusinessException;
import ps.lylb.ai.knowledge.util.PageResponse;
import ps.lylb.ai.knowledge.util.SqlValidator;

import javax.annotation.Resource;
import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@Service
public class KnowledgeConfigServiceImpl implements KnowledgeConfigService {

    @Resource
    private KnowledgeConfigMapper knowledgeConfigMapper;

    @Resource
    private ps.lylb.ai.knowledge.service.KnowledgeAuditService knowledgeAuditService;

    @Override
    public Long create(KnowledgeConfigCreateRequest request) {
        // SQL 注入防护：只允许 SELECT
        SqlValidator.validateSelectOnly(request.getQuerySql());
        // 聚合字段校验
        validateGroupConfig(request.getGroupField(), request.getGroupTemplate(), request.getGroupMaxRecords());

        KnowledgeConfigDO configDO = new KnowledgeConfigDO();
        BeanUtils.copyProperties(request, configDO);
        // 设置默认值
        if (configDO.getChunkMode() == null) {
            configDO.setChunkMode(ChunkMode.AUTOMATIC);
        }
        if (configDO.getIndexingTechnique() == null) {
            configDO.setIndexingTechnique(IndexingTechnique.HIGH_QUALITY);
        }
        if (configDO.getRetrievalMethod() == null) {
            configDO.setRetrievalMethod(RetrievalMethod.SEMANTIC_SEARCH);
        }
        if (configDO.getSyncEnabled() == null) {
            configDO.setSyncEnabled(0);
        }
        if (configDO.getGroupMaxRecords() == null && configDO.getGroupField() != null) {
            configDO.setGroupMaxRecords(100);
        }
        knowledgeConfigMapper.insert(configDO);
        return configDO.getId();
    }

    @Override
    public void update(KnowledgeConfigUpdateRequest request) {
        KnowledgeConfigDO configDO = knowledgeConfigMapper.selectById(request.getId());
        if (configDO == null) {
            throw new BusinessException("配置不存在");
        }
        // 如果更新了 querySql，需要重新校验
        if (request.getQuerySql() != null) {
            SqlValidator.validateSelectOnly(request.getQuerySql());
        }
        // 聚合字段校验（合并请求值和已有值）
        String groupField = request.getGroupField() != null ? request.getGroupField() : configDO.getGroupField();
        String groupTemplate = request.getGroupTemplate() != null ? request.getGroupTemplate() : configDO.getGroupTemplate();
        Integer groupMaxRecords = request.getGroupMaxRecords() != null ? request.getGroupMaxRecords() : configDO.getGroupMaxRecords();
        validateGroupConfig(groupField, groupTemplate, groupMaxRecords);
        // 配置审计（CONFIG_CHANGE：配置决定数据怎么变成知识，必须可追溯）
        String beforeJson = com.alibaba.fastjson.JSON.toJSONString(configDO);
        // 非null字段才覆盖（忽略 null 值和 id）
        BeanHelper.copyNonNullProperties(request, configDO, "id");
        knowledgeConfigMapper.updateById(configDO);
        knowledgeAuditService.record("CONFIG_CHANGE", "operator", "CONFIG",
                String.valueOf(configDO.getId()), beforeJson,
                com.alibaba.fastjson.JSON.toJSONString(configDO), null,
                "知识库配置更新");
    }

    @Override
    public KnowledgeConfigVO getById(Long id) {
        KnowledgeConfigDO configDO = knowledgeConfigMapper.selectById(id);
        if (configDO == null) {
            throw new BusinessException("配置不存在");
        }
        return convertToVO(configDO);
    }

    @Override
    public PageResponse<KnowledgeConfigVO> page(KnowledgeConfigPageRequest request) {
        Page<KnowledgeConfigDO> page = new Page<>(request.getPageNum(), request.getPageSize());
        IPage<KnowledgeConfigDO> result = knowledgeConfigMapper.selectPageByCondition(
                page, request.getDatasetName(), request.getSyncEnabled());
        List<KnowledgeConfigVO> voList = result.getRecords().stream()
                .map(this::convertToVO)
                .collect(Collectors.toList());
        return PageResponse.of(result.getTotal(), voList);
    }

    @Override
    public void deleteById(Long id) {
        knowledgeConfigMapper.deleteById(id);
    }

    @Override
    public List<KnowledgeConfigVO> listEnabled() {
        List<KnowledgeConfigDO> list = knowledgeConfigMapper.selectEnabled();
        return list.stream().map(this::convertToVO).collect(Collectors.toList());
    }

    @Override
    public void updateDatasetId(Long configId, String datasetId) {
        KnowledgeConfigDO configDO = knowledgeConfigMapper.selectById(configId);
        if (configDO == null) {
            throw new BusinessException("配置不存在");
        }
        configDO.setDatasetId(datasetId);
        knowledgeConfigMapper.updateById(configDO);
    }

    @Override
    public void updateLastRowCount(Long configId, int rowCount) {
        KnowledgeConfigDO configDO = new KnowledgeConfigDO();
        configDO.setId(configId);
        configDO.setLastRowCount(rowCount);
        knowledgeConfigMapper.updateById(configDO);
    }

    private KnowledgeConfigVO convertToVO(KnowledgeConfigDO configDO) {
        if (configDO == null) {
            return null;
        }
        KnowledgeConfigVO vo = new KnowledgeConfigVO();
        BeanUtils.copyProperties(configDO, vo);
        return vo;
    }

    /**
     * 校验聚合配置
     */
    private void validateGroupConfig(String groupField, String groupTemplate, Integer groupMaxRecords) {
        if (groupField != null && !groupField.trim().isEmpty()) {
            if (groupTemplate == null || groupTemplate.trim().isEmpty()) {
                throw new BusinessException("聚合模式下组内模板(groupTemplate)不能为空");
            }
        }
        if (groupMaxRecords != null && (groupMaxRecords < 1 || groupMaxRecords > 1000)) {
            throw new BusinessException("单文档最大记录数(groupMaxRecords)范围为1-1000");
        }
    }
}
