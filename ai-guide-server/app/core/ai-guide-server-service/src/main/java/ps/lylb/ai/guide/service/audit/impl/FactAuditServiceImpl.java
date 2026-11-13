package ps.lylb.ai.guide.service.audit.impl;

import cn.hutool.core.util.IdUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import ps.lylb.ai.guide.dal.dataobject.MessageFactDO;
import ps.lylb.ai.guide.dal.mapper.MessageFactMapper;
import ps.lylb.ai.guide.model.facts.ExcludedItem;
import ps.lylb.ai.guide.model.facts.FactItem;
import ps.lylb.ai.guide.service.audit.FactAuditService;
import ps.lylb.ai.guide.util.JsonUtil;

import javax.annotation.Resource;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 事实审计服务实现
 * R4 红线：观测可采样，审计不可 —— 批量同步写（≤30行 <20ms），失败重试1次后告警不阻塞响应
 */
@Slf4j
@Service
public class FactAuditServiceImpl implements FactAuditService {

    @Resource
    private MessageFactMapper messageFactMapper;

    @Override
    public void recordBatch(AuditContext context, List<FactItem> facts, List<ExcludedItem> excluded) {
        List<MessageFactDO> rows = new ArrayList<>();
        if (facts != null) {
            for (FactItem fact : facts) {
                MessageFactDO row = baseRow(context);
                row.setSourceId(fact.getSourceId());
                row.setSourceType(fact.getSourceType());
                row.setFactFields(JsonUtil.toJson(fact.getFields()));
                row.setFactStatus(fact.getStatus());
                row.setSnapshotAt(fact.getSnapshotAt() == null
                        ? LocalDateTime.now() : toLocalDateTime(fact.getSnapshotAt()));
                row.setExcluded(0);
                // DDL 规范 NOT NULL+DEFAULT：批插显式列，null 会破坏约束
                row.setExcludeReason("");
                row.setAnswerQuoted(isAlive(fact) ? 1 : 0);
                rows.add(row);
            }
        }
        if (excluded != null) {
            for (ExcludedItem item : excluded) {
                MessageFactDO row = baseRow(context);
                row.setSourceId(item.getSourceId());
                row.setSourceType(item.getSourceType());
                row.setFactFields("{}");
                row.setFactStatus("UNKNOWN");
                row.setSnapshotAt(LocalDateTime.now());
                row.setExcluded(1);
                row.setExcludeReason(item.getReason() == null ? "" : item.getReason());
                row.setAnswerQuoted(0);
                rows.add(row);
            }
        }
        if (rows.isEmpty()) {
            return;
        }
        insertWithRetry(rows, context);
    }

    private void insertWithRetry(List<MessageFactDO> rows, AuditContext context) {
        for (int attempt = 1; attempt <= 2; attempt++) {
            try {
                messageFactMapper.batchInsert(rows);
                return;
            } catch (Exception e) {
                if (attempt == 1) {
                    log.warn("事实审计写入失败，重试1次: messageId={}, {}", context.getMessageId(), e.getMessage());
                } else {
                    // 覆盖率红线被破坏：必须告警（接现有监控）
                    log.error("事实审计写入最终失败，事实可溯源覆盖率受损，需人工补数: messageId={}, rows={}, {}",
                            context.getMessageId(), rows.size(), e.getMessage());
                }
            }
        }
    }

    private boolean isAlive(FactItem fact) {
        return fact.getFields() != null && !fact.getFields().isEmpty();
    }

    private MessageFactDO baseRow(AuditContext context) {
        MessageFactDO row = new MessageFactDO();
        row.setId(IdUtil.getSnowflake(1, 1).nextId());
        row.setMessageId(context.getMessageId());
        row.setSessionId(context.getSessionId());
        row.setUserId(context.getUserId());
        row.setStoreCode(context.getStoreCode());
        row.setTraceId(context.getTraceId());
        row.setGrade(context.getGrade());
        row.setVerifyBatchId(context.getVerifyBatchId());
        row.setDegradeLevel(context.getDegradeLevel());
        row.setVerifyCostMs((int) context.getVerifyCostMs());
        row.setCreateBy("guide-server");
        row.setUpdateBy("guide-server");
        return row;
    }

    private LocalDateTime toLocalDateTime(long epochMs) {
        return LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(epochMs),
                java.time.ZoneId.systemDefault());
    }
}
