package ps.lylb.ai.api.server.integration.partner;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.crypto.SecureUtil;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.serializer.SerializerFeature;
import lombok.experimental.UtilityClass;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * partner 开放平台签名工具，与服务端 {@code SignChecker} 同算法。
 *
 * <p>两套签名算法（不可混用）：
 * <ul>
 *   <li>换 token：{@code md5(appId + timestamp + sha256(secret))}</li>
 *   <li>调业务：{@code md5(appId + accessToken + timestamp + 字典序query参数 + bodyJson)}</li>
 * </ul>
 *
 * @author: Leo
 * @date: 2026/7/17
 */
@UtilityClass
public class PartnerSignUtil {

    /** 签名公共参数，不参与业务参数拼接 */
    private static final List<String> IGNORED_KEYS =
            Arrays.asList("appId", "accessToken", "timestamp", "sign");

    /**
     * 换 token 的签名：md5(appId + timestamp + sha256(secret))。
     *
     * @param appId     应用标识
     * @param timestamp 毫秒时间戳
     * @param secret    明文 secret
     * @return 32 位小写 hex
     */
    public String tokenSign(String appId, long timestamp, String secret) {
        return SecureUtil.md5(appId + timestamp + SecureUtil.sha256(secret));
    }

    /**
     * 业务接口的 body 序列化（与服务端 bodyJson 一致）。
     * 空值记作 ""；否则按 {@link SerializerFeature#MapSortField} 递归字典序、紧凑无空格输出。
     *
     * @param body 请求体（建议传 Map / JSONObject，POJO 字段顺序不可控，勿用）
     * @return 参与签名的 bodyJson 字符串
     */
    public String bodyJson(Object body) {
        if (ObjectUtil.isEmpty(body)) {
            return "";
        }
        Object ordered = body instanceof Map ? new TreeMap<>((Map<?, ?>) body) : body;
        return JSON.toJSONString(ordered, SerializerFeature.MapSortField);
    }

    /**
     * 业务接口签名：md5(appId + accessToken + timestamp + 字典序query参数 + bodyJson)。
     *
     * @param appId       应用标识
     * @param accessToken 换取到的 access_token
     * @param timestamp   毫秒时间戳
     * @param queryParams URL Query 参数（公共 4 项会被剔除）
     * @param bodyJson    {@link #bodyJson(Object)} 的结果
     * @return 32 位小写 hex
     */
    public String bizSign(String appId, String accessToken, long timestamp,
                          Map<String, ?> queryParams, String bodyJson) {
        String prefix = appId + accessToken + timestamp;
        String params = queryParams == null ? "" : queryParams.entrySet().stream()
                .filter(e -> !IGNORED_KEYS.contains(e.getKey()))
                .filter(e -> !ObjectUtil.isEmpty(e.getValue()))
                .sorted(Map.Entry.comparingByKey())
                .map(e -> String.valueOf(e.getValue()))
                .collect(Collectors.joining());
        return SecureUtil.md5(prefix + params + (bodyJson == null ? "" : bodyJson));
    }
}
