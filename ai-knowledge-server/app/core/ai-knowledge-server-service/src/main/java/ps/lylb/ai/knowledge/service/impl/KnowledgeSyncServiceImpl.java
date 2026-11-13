package ps.lylb.ai.knowledge.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import ps.lylb.ai.knowledge.dal.dataobject.ChunkMappingDO;
import ps.lylb.ai.knowledge.dal.dataobject.KnowledgeDocumentMappingDO;
import ps.lylb.ai.knowledge.dal.dataobject.SyncFailDetailDO;
import ps.lylb.ai.knowledge.dal.mapper.ChunkMappingMapper;
import ps.lylb.ai.knowledge.dal.mapper.KnowledgeDocumentMappingMapper;
import ps.lylb.ai.knowledge.dal.mapper.SyncFailDetailMapper;
import ps.lylb.ai.knowledge.integration.DifyKnowledgeClient;
import ps.lylb.ai.knowledge.model.dto.ChunkMappingDTO;
import ps.lylb.ai.knowledge.model.dto.DocumentMappingDTO;
import ps.lylb.ai.knowledge.model.enums.SyncStatus;
import ps.lylb.ai.knowledge.service.KnowledgeSyncService;

import javax.annotation.Resource;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@Service
public class KnowledgeSyncServiceImpl implements KnowledgeSyncService {

    @Resource
    private KnowledgeDocumentMappingMapper documentMappingMapper;

    @Resource
    private SyncFailDetailMapper syncFailDetailMapper;

    @Resource
    private ChunkMappingMapper chunkMappingMapper;

    @Resource
    private DifyKnowledgeClient difyKnowledgeClient;

    @Override
    public List<DocumentMappingDTO> listSyncedByConfigId(Long configId, String datasetId) {
        List<KnowledgeDocumentMappingDO> dos = documentMappingMapper.selectSyncedByConfigId(configId, datasetId);
        return dos.stream().map(this::toDTO).collect(Collectors.toList());
    }

    @Override
    public void upsertMapping(DocumentMappingDTO dto) {
        KnowledgeDocumentMappingDO DO = toDO(dto);
        DO.setSyncStatus(SyncStatus.SYNCED);
        DO.setLastSyncTime(LocalDateTime.now());
        documentMappingMapper.upsert(DO);
    }

    @Override
    public DocumentMappingDTO ensureMapping(DocumentMappingDTO dto) {
        KnowledgeDocumentMappingDO existing = documentMappingMapper.selectOne(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<KnowledgeDocumentMappingDO>()
                        .eq(KnowledgeDocumentMappingDO::getDatasetId, dto.getDatasetId())
                        .eq(KnowledgeDocumentMappingDO::getConfigId, dto.getConfigId())
                        .eq(KnowledgeDocumentMappingDO::getSourceId, dto.getSourceId())
                        .eq(KnowledgeDocumentMappingDO::getIsDeleted, 0)
                        .last("LIMIT 1"));
        if (existing == null) {
            KnowledgeDocumentMappingDO DO = toDO(dto);
            DO.setId(cn.hutool.core.util.IdUtil.getSnowflake(1, 1).nextId());
            DO.setSyncStatus(SyncStatus.SYNCED);
            DO.setLastSyncTime(LocalDateTime.now());
            documentMappingMapper.insert(DO);
            return toDTO(DO);
        }
        existing.setSourceTitle(dto.getSourceTitle());
        existing.setContentHash(dto.getContentHash());
        existing.setContentText(dto.getContentText());
        existing.setSyncMode(dto.getSyncMode());
        existing.setSyncStatus(SyncStatus.SYNCED);
        existing.setLastSyncTime(LocalDateTime.now());
        documentMappingMapper.updateById(existing);
        return toDTO(existing);
    }

    @Override
    public void updateMapping(DocumentMappingDTO dto) {
        KnowledgeDocumentMappingDO DO = toDO(dto);
        DO.setSyncStatus(SyncStatus.SYNCED);
        DO.setLastSyncTime(LocalDateTime.now());
        documentMappingMapper.updateById(DO);
    }

    @Override
    public void updateMappingRaw(DocumentMappingDTO dto) {
        // 不强制 SYNCED：保留调用方给定的 syncStatus（如 MANUAL_EDITED 运营手改保护）
        KnowledgeDocumentMappingDO DO = toDO(dto);
        documentMappingMapper.updateById(DO);
    }

    @Override
    public List<DocumentMappingDTO> detectAndDeleteOrphans(Long configId, String datasetId, List<String> activeSourceIds) {
        List<KnowledgeDocumentMappingDO> orphans = documentMappingMapper.selectOrphanedByConfigId(configId, datasetId, activeSourceIds);
        for (KnowledgeDocumentMappingDO orphan : orphans) {
            // 联动清理 chunk 映射（孤儿块同步删除）；Milvus 行由 Biz 批次末联动删除
            chunkMappingMapper.selectByMappingId(orphan.getId())
                    .forEach(chunk -> chunkMappingMapper.deleteById(chunk.getId()));
            orphan.setSyncStatus(SyncStatus.DELETED);
            documentMappingMapper.updateById(orphan);
        }
        return orphans.stream().map(this::toDTO).collect(Collectors.toList());
    }

    @Override
    public void insertFailDetail(Long recordId, String sourceId, String sourceTitle, String failReason) {
        SyncFailDetailDO detail = new SyncFailDetailDO();
        detail.setRecordId(recordId);
        detail.setSourceId(sourceId);
        detail.setSourceTitle(sourceTitle);
        detail.setFailReason(failReason);
        detail.setStatus(SyncStatus.PENDING);
        syncFailDetailMapper.insert(detail);
    }

    @Override
    public int deleteMappingsByDatasetId(String datasetId) {
        // 物理删除：绕过 @TableLogic，避免软删残留继续占用 uk_source 唯一键导致重同步 INSERT 冲突
        return documentMappingMapper.hardDeleteByDatasetId(datasetId);
    }

    private DocumentMappingDTO toDTO(KnowledgeDocumentMappingDO DO) {
        DocumentMappingDTO dto = new DocumentMappingDTO();
        BeanUtils.copyProperties(DO, dto);
        return dto;
    }

    private KnowledgeDocumentMappingDO toDO(DocumentMappingDTO dto) {
        KnowledgeDocumentMappingDO DO = new KnowledgeDocumentMappingDO();
        BeanUtils.copyProperties(dto, DO);
        return DO;
    }

    @Override
    public List<ChunkMappingDTO> listChunksByMappingId(Long mappingId) {
        return chunkMappingMapper.selectByMappingId(mappingId).stream()
                .map(this::toChunkDTO)
                .collect(Collectors.toList());
    }

    @Override
    public List<ChunkMappingDTO> listSyncedChunksByConfigId(Long configId) {
        return chunkMappingMapper.selectSyncedByConfigId(configId).stream()
                .map(this::toChunkDTO)
                .collect(Collectors.toList());
    }

    @Override
    public void insertChunk(ChunkMappingDTO chunk) {
        ChunkMappingDO DO = toChunkDO(chunk);
        // 表主键非自增：显式雪花 id
        DO.setId(cn.hutool.core.util.IdUtil.getSnowflake(1, 1).nextId());
        DO.setSyncStatus(SyncStatus.SYNCED);
        DO.setLastSyncTime(LocalDateTime.now());
        chunkMappingMapper.insert(DO);
        chunk.setId(DO.getId());
    }

    @Override
    public void updateChunk(ChunkMappingDTO chunk) {
        ChunkMappingDO DO = toChunkDO(chunk);
        DO.setSyncStatus(SyncStatus.SYNCED);
        DO.setLastSyncTime(LocalDateTime.now());
        chunkMappingMapper.updateById(DO);
    }

    @Override
    public void deleteChunksByMappingId(Long mappingId) {
        List<ChunkMappingDO> chunks = chunkMappingMapper.selectByMappingId(mappingId);
        for (ChunkMappingDO chunk : chunks) {
            chunk.setSyncStatus(SyncStatus.DELETED);
            chunkMappingMapper.deleteById(chunk.getId());
        }
    }

    @Override
    public void deleteChunkById(Long id) {
        chunkMappingMapper.deleteById(id);
    }

    private ChunkMappingDTO toChunkDTO(ChunkMappingDO DO) {
        ChunkMappingDTO dto = new ChunkMappingDTO();
        BeanUtils.copyProperties(DO, dto);
        return dto;
    }

    private ChunkMappingDO toChunkDO(ChunkMappingDTO dto) {
        ChunkMappingDO DO = new ChunkMappingDO();
        BeanUtils.copyProperties(dto, DO);
        return DO;
    }
}
