package ps.lylb.ai.api.server.integration.partner;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 签名算法对齐《开放平台接口文档》样例：
 * <ul>
 *   <li>§3.3 换 token 向量</li>
 *   <li>§4.3 业务接口向量</li>
 * </ul>
 * 两个向量与服务端逐字节一致，是签名正确性的自动化兜底。
 *
 * @author: Leo
 * @date: 2026/7/17
 */
class PartnerSignUtilTest {

    /**
     * 换 token 签名：md5(appId + timestamp + sha256(secret))。
     */
    @Test
    void tokenSign_matchesDocVector() {
        String sign = PartnerSignUtil.tokenSign("PARTNER_001", 1700000000000L, "a1B2c3D4e5");
        assertEquals("352066786b49083f16c2a97c509f92bf", sign);
    }

    /**
     * 业务接口签名：md5(appId + accessToken + timestamp + 字典序query参数 + bodyJson)。
     */
    @Test
    void bizSign_matchesDocVector() {
        List<String> storeNos = Arrays.asList("100001", "100002");
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("storeNos", storeNos);

        String bodyJson = PartnerSignUtil.bodyJson(body);
        assertEquals("{\"storeNos\":[\"100001\",\"100002\"]}", bodyJson);

        String sign = PartnerSignUtil.bizSign(
                "PARTNER_001", "demo_access_token_value", 1700000001000L,
                Collections.emptyMap(), bodyJson);
        assertEquals("b18161196f233aa76e8cc62c16aa560a", sign);
    }
}
