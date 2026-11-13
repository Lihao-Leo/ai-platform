package ps.lylb.ai.api.server.web;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@ComponentScan({"ps.lylb"})
@EnableScheduling
@EnableAsync
@MapperScan({"ps.lylb.ai.api.server.dal.mapper"})
@EnableFeignClients(basePackages = "ps.lylb.ai.api.server.integration")
public class Application {

    public static void main(String[] args) {
        SpringApplication.run(Application.class, args);
    }

}
