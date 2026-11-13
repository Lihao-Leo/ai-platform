package ps.lylb.ai.guide.web;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.data.elasticsearch.ElasticsearchDataAutoConfiguration;
import org.springframework.boot.autoconfigure.elasticsearch.ElasticsearchRestClientAutoConfiguration;
import org.springframework.boot.actuate.autoconfigure.elasticsearch.ElasticSearchRestHealthContributorAutoConfiguration;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * AI 导购目标态链路服务
 * L1 接入网关 → L2 理解 → L3 检索 → L3.5 事实核验 → L4 生成对接 → 输出治理
 */
@SpringBootApplication(exclude = {
        // ES 客户端由 integration 模块自管（mock 可切换），排除 Boot 自动装配与健康检查
        ElasticsearchRestClientAutoConfiguration.class,
        ElasticsearchDataAutoConfiguration.class,
        ElasticSearchRestHealthContributorAutoConfiguration.class})
@EnableScheduling
@ComponentScan({"ps.lylb"})
@MapperScan("ps.lylb.ai.guide.dal.mapper")
public class AiGuideServerWebApplication {

    public static void main(String[] args) {
        SpringApplication.run(AiGuideServerWebApplication.class, args);
    }

}
