package ps.lylb.ai.api.server.integration.partner;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 对真实 UAT 环境的端到端冒烟测试：直接用 {@link PartnerOpenapiClient} 真实代码走
 * 取 token → 算签名 → 调 getStoreListByCodes 全链路。
 *
 * <p>本机连不到内网 Redis 哨兵，故注入一个"恒缓存未命中"的 {@link StringRedisTemplate} mock，
 * 使其每次都走真实换 token（验证换 token + 调接口链路）；Redis 缓存/加锁逻辑不在本测试范围。
 *
 * <p>需本机可达 UAT 且凭证有效。默认交由人工触发运行，不放入常规 CI。
 *
 * @author: Leo
 * @date: 2026/7/17
 */
@Disabled("需内网可达 UAT 且凭证有效，手动启用：临时去掉本注解后 mvn -pl app/service/ai-api-server-integration -am test -Dtest=PartnerOpenapiClientLiveTest -Dsurefire.failIfNoSpecifiedTests=false")
class PartnerOpenapiClientLiveTest {

    private static PartnerProperties uatProps() {
        PartnerProperties props = new PartnerProperties();
        props.setBaseUrl("http://partner-openapi-uat.example.com");
        props.setAppId("partner_app_uat");
        props.setSecret("CHANGE_ME_PARTNER_SECRET_UAT");
        props.setTokenPath("/openapi/api/token/v2");
        props.setStoreListPath("/openapi/api/staff/new/interface/getStoreListByCodes");
        props.setConnectTimeoutMs(8000);
        props.setReadTimeoutMs(20000);
        return props;
    }

    /**
     * 构造一个恒缓存未命中的 token 服务（Redis mock），用于打真实 UAT 验证换 token + 调接口。
     */
    @SuppressWarnings("unchecked")
    private static PartnerTokenService tokenServiceCacheBypass(PartnerProperties props) {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> ops = (ValueOperations<String, String>) mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(ops);
        when(ops.get(anyString())).thenReturn(null);
        when(ops.setIfAbsent(anyString(), anyString(), anyLong(), any(TimeUnit.class))).thenReturn(true);
        return new PartnerTokenService(props, redis);
    }

    @Test
    void getStoreListByCodes_live() {
        PartnerProperties props = uatProps();
        PartnerTokenService tokenService = tokenServiceCacheBypass(props);
        PartnerOpenapiClient client = new PartnerOpenapiClient(props, tokenService);

        // UAT 无此门店号时上游返回空数组；只要不抛异常、返回非 null，即代表换 token+调用链路打通
        List<Map<String, Object>> data = client.getStoreListByCodes(Arrays.asList("9972717606"));
        assertNotNull(data);
        System.out.println("getStoreListByCodes result size = " + data.size());
    }
}
