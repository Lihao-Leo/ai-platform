package ps.lylb.ai.guide.web.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.yaml.snakeyaml.Yaml;

/**
 * YAML 解析器（Dify DSL 静态检查用）
 */
@Configuration
public class YamlConfig {

    @Bean
    public Yaml yamlParser() {
        return new Yaml();
    }
}
