package ps.lylb.ai.guide.integration.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Mock 切换配置（guide.mock.*）
 * 本地/冒烟默认全开；testnew/prod 全关。
 * ES/Milvus SDK 客户端仅在对应 mock=false 时实例化。
 */
@Data
@Component
@ConfigurationProperties(prefix = "guide.mock")
public class GuideMockProperties {

    /** 总开关（占位，未按通道拆分的场景用） */
    private boolean enabled = false;

    /** Dify 生成 mock */
    private boolean dify = false;

    /** ES 检索通道 mock */
    private boolean es = false;

    /** Milvus 检索通道 mock */
    private boolean milvus = false;

    /** Embedding 服务 mock */
    private boolean embedding = false;

    /** 商品事实 mock */
    private boolean product = false;

    /** 价格事实 mock */
    private boolean price = false;

    /** 库存事实 mock */
    private boolean stock = false;

    /** 活动事实 mock */
    private boolean activity = false;

    /** mock 处理延迟(ms)，模拟真实耗时 */
    private long delayMs = 0;
}
