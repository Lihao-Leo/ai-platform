package ps.lylb.ai.knowledge.web;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
@ComponentScan({"ps.lylb"})
@MapperScan("ps.lylb.ai.knowledge.dal.mapper")
@EnableFeignClients({"ps.lylb.ai.knowledge.integration"})
@EnableAsync
public class AiKnowledgeServerWebApplication {

    public static void main(String[] args) {
        SpringApplication.run(AiKnowledgeServerWebApplication.class, args);
    }

}
