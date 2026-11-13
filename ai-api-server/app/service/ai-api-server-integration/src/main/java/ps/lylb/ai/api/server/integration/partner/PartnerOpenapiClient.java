package ps.lylb.ai.api.server.integration.partner;

import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * partner 开放平台业务调用客户端。
 *
 * <p>用 hutool {@link HttpRequest} 命令式调用：body 参与签名，必须与服务端 byte 级一致，
 * 因此 body 以手算的 bodyJson 原样发出，避免任何框架重序列化导致签名不一致。
 *
 * @author: Leo
 * @date: 2026/7/17
 */
@Slf4j
@Service
public class PartnerOpenapiClient {

    private final PartnerProperties props;
    private final PartnerTokenService tokenService;

    public PartnerOpenapiClient(PartnerProperties props, PartnerTokenService tokenService) {
        this.props = props;
        this.tokenService = tokenService;
    }

    /**
     * 按门店号批量查门店信息（透传上游 getStoreListByCodes）。
     *
     * @param storeNos 门店号列表
     * @return 门店信息列表（上游 data 数组），无匹配返回空列表
     */
    public List<Map<String, Object>> getStoreListByCodes(List<String> storeNos) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("storeNos", storeNos);
        String bodyJson = PartnerSignUtil.bodyJson(body);
        return doCall(bodyJson, true);
    }

    private List<Map<String, Object>> doCall(String bodyJson, boolean retryOn401) {
        String token = tokenService.getAccessToken();
        long timestamp = System.currentTimeMillis();
        String sign = PartnerSignUtil.bizSign(
                props.getAppId(), token, timestamp, Collections.emptyMap(), bodyJson);
        String url = props.getBaseUrl() + props.getStoreListPath()
                + "?appId=" + enc(props.getAppId())
                + "&accessToken=" + enc(token)
                + "&timestamp=" + timestamp
                + "&sign=" + enc(sign);

        log.info("partner getStoreListByCodes, path={}", props.getStoreListPath());
        try (HttpResponse response = HttpRequest.post(url)
                .header("Content-Type", "application/json")
                .timeout(props.getReadTimeoutMs())
                .body(bodyJson)
                .execute()) {
            int status = response.getStatus();
            if (status == 401 && retryOn401) {
                log.warn("partner getStoreListByCodes 401, refresh token and retry once");
                tokenService.refresh();
                return doCall(bodyJson, false);
            }
            if (status != 200) {
                throw new RuntimeException("getStoreListByCodes 调用失败, HTTP " + status + ": " + response.body());
            }
            JSONObject json = JSON.parseObject(response.body());
            JSONArray data = json.getJSONArray("data");
            if (data == null || data.isEmpty()) {
                return Collections.emptyList();
            }
            // JSONObject implements Map<String,Object>，可直接放入结果
            List<Map<String, Object>> result = new ArrayList<>(data.size());
            for (int i = 0; i < data.size(); i++) {
                result.add(data.getJSONObject(i));
            }
            return result;
        }
    }

    private static String enc(String value) {
        return value == null ? "" : URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
