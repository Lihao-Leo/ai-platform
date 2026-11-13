package ps.lylb.ai.knowledge.biz.job;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import ps.lylb.ai.knowledge.biz.KnowledgeSyncBiz;
import tech.powerjob.worker.core.processor.ProcessResult;
import tech.powerjob.worker.core.processor.sdk.BasicProcessor;
import tech.powerjob.worker.core.processor.TaskContext;

import javax.annotation.Resource;

/**
 * PowerJob 知识库每日同步任务
 * Cron: 0 0/30 2-6 * * ? (每日 2:00-6:00，每30分钟)
 */
@Slf4j
@Component
public class KnowledgeDailySyncJob implements BasicProcessor {

    @Resource
    private KnowledgeSyncBiz knowledgeSyncBiz;

    @Override
    public ProcessResult process(TaskContext taskContext) {
        try {
            log.info("知识库同步任务开始执行");
            knowledgeSyncBiz.executeFullSync();
            log.info("知识库同步任务执行完成");
            return new ProcessResult(true, "同步完成");
        } catch (Exception e) {
            log.error("知识库同步任务执行失败", e);
            return new ProcessResult(false, "同步失败: " + e.getMessage());
        }
    }
}
