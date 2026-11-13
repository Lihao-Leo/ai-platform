package ps.lylb.ai.gateway;

import com.ctrip.framework.apollo.spring.annotation.EnableApolloConfig;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.stereotype.Indexed;

/**
 * AI网关启动类
 */
@Indexed
@EnableApolloConfig
@EnableConfigurationProperties
@EnableCaching
@SpringBootApplication
public class AiGatewayApplication {

    public static void main(String[] args) {
        SpringApplication application = new SpringApplication(AiGatewayApplication.class);
        application.setWebApplicationType(WebApplicationType.REACTIVE);
        application.run(args);
    }
}
