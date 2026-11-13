package ps.lylb.ai.knowledge.web.controller;

import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ps.lylb.ai.knowledge.biz.chunk.MilvusRepublishService;
import ps.lylb.ai.knowledge.util.Result;

import javax.annotation.Resource;
import java.util.HashMap;
import java.util.Map;

/**
 * Milvus 运维接口（对账补发：批次超时/中断/发布失败后的数据修复入口）
 */
@Slf4j
@RestController
@RequestMapping("/milvus")
public class MilvusOpsController {

    @Resource
    private MilvusRepublishService milvusRepublishService;

    /**
     * 按配置补发全部已同步主体到 Milvus（幂等：主键 upsert 覆盖）
     */
    @PostMapping("/republish")
    public Result<Map<String, Object>> republish(@RequestParam Long configId) {
        int sources = milvusRepublishService.republish(configId);
        Map<String, Object> data = new HashMap<>();
        data.put("configId", configId);
        data.put("publishedSources", sources);
        return Result.success(data);
    }
}
