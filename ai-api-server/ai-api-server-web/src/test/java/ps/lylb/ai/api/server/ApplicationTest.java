package ps.lylb.ai.api.server;

import com.alibaba.fastjson.JSON;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.test.context.SpringBootTest;
import ps.lylb.ai.api.server.web.Application;

/**
 * @author Chen
 * @date 2025-10-16
 */
@Slf4j
@SpringBootTest(classes = Application.class)
public class ApplicationTest {

    public void print(Object o) {
        log.info("===> obj: {}", JSON.toJSONString(o));
    }

}
