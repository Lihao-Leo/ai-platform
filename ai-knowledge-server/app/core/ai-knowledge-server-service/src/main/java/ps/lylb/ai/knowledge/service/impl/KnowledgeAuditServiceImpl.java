package ps.lylb.ai.knowledge.service.impl;

import cn.hutool.core.util.IdUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import ps.lylb.ai.knowledge.dal.dataobject.KnowledgeAuditDO;
import ps.lylb.ai.knowledge.dal.mapper.KnowledgeAuditMapper;
import ps.lylb.ai.knowledge.service.KnowledgeAuditService;

import javax.annotation.Resource;

/**
 * 知识审计服务实现（append-only）
 */
@Slf4j
@Service
public class KnowledgeAuditServiceImpl implements KnowledgeAuditService {

    @Resource
    private KnowledgeAuditMapper knowledgeAuditMapper;

    @Override
    public void record(String auditType, String operator, String objectType, String objectId,
                       String beforeJson, String afterJson, String batchId, String remark) {
        try {
            KnowledgeAuditDO audit = new KnowledgeAuditDO();
            audit.setId(IdUtil.getSnowflake(1, 1).nextId());
            audit.setAuditType(auditType);
            audit.setOperator(operator == null ? "system" : operator);
            audit.setObjectType(objectType);
            audit.setObjectId(objectId == null ? "" : objectId);
            audit.setBeforeJson(beforeJson);
            audit.setAfterJson(afterJson);
            audit.setBatchId(batchId == null ? "" : batchId);
            audit.setRemark(remark == null ? "" : remark);
            audit.setCreateBy("knowledge-server");
            audit.setUpdateBy("knowledge-server");
            knowledgeAuditMapper.insert(audit);
        } catch (Exception e) {
            log.error("审计写入失败(不阻断主流程): type={}, objectId={}, {}",
                    auditType, objectId, e.getMessage());
        }
    }
}
