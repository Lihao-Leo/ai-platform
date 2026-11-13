package ps.lylb.ai.knowledge.model.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 单个配置的同步结果
 */
@Data
public class SyncResult {

    private int totalCount;
    private int insertCount;
    private int updateCount;
    private int skipCount;
    private int failCount;
    private int deleteCount;

    /** chunk 级计数（批次 diff 报告） */
    private int chunkInsertCount;
    private int chunkUpdateCount;
    private int chunkDeleteCount;

    /** 空块行数（质量门禁：空字段率） */
    private int blankRowCount;

    /** 同步过程中收集到的活跃 sourceId，用于后续孤儿检测 */
    private List<String> activeSourceIds = new ArrayList<>();

    public void incrementTotal() { totalCount++; }
    public void incrementInsert() { insertCount++; }
    public void incrementUpdate() { updateCount++; }
    public void incrementSkip() { skipCount++; }
    public void incrementFail() { failCount++; }
    public void incrementChunkInsert() { chunkInsertCount++; }
    public void incrementChunkUpdate() { chunkUpdateCount++; }
    public void incrementChunkDelete() { chunkDeleteCount++; }
    public void incrementBlank() { blankRowCount++; }

    public void addChunkCounts(int inserted, int updated, int deleted) {
        chunkInsertCount += inserted;
        chunkUpdateCount += updated;
        chunkDeleteCount += deleted;
    }

    public void addActiveSourceId(String sourceId) {
        if (sourceId != null) {
            activeSourceIds.add(sourceId);
        }
    }

    /**
     * 合并两个 SyncResult
     */
    public void merge(SyncResult other) {
        this.totalCount += other.totalCount;
        this.insertCount += other.insertCount;
        this.updateCount += other.updateCount;
        this.skipCount += other.skipCount;
        this.failCount += other.failCount;
        this.deleteCount += other.deleteCount;
        this.chunkInsertCount += other.chunkInsertCount;
        this.chunkUpdateCount += other.chunkUpdateCount;
        this.chunkDeleteCount += other.chunkDeleteCount;
        this.blankRowCount += other.blankRowCount;
        this.activeSourceIds.addAll(other.activeSourceIds);
    }
}
