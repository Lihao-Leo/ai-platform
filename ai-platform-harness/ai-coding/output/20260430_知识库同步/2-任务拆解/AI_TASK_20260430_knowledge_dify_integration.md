# AI 开发任务单

## 📋 基本信息
- **需求名称**：知识库同步 - Dify API 集成层
- **需求日期**：2026-04-30
- **目标服务**：☐ ai-gateway　　☑ ai-knowledge-server
- **关联技术方案**：`docs/技术方案_知识库同步.md`

## 🎯 本次需要实现的功能
1. DifyKnowledgeClient：封装 Dify Knowledge API 调用（integration 层）
2. 创建知识库：POST `/v1/datasets`（name + permission）
3. 创建文档（文本推送）：POST `/v1/datasets/{dataset_id}/document/create_by_text`
   - 传入拼装好的文本（name + text + chunk_mode / separator / max_tokens / indexing_technique）
4. 删除文档：DELETE `/v1/datasets/{dataset_id}/documents/{document_id}`
5. 异常处理：Dify API 限流（429）时重试、超时处理、日志记录

## 📦 需要新增/修改的文件

### knowledge-server
| 层 | 文件 | 新增/修改 |
|---|---|---|
| Controller | | ☐ 新增　☐ 修改　☑ 不涉及 |
| Biz | | ☐ 新增　☐ 修改　☑ 不涉及 |
| Service | | ☐ 新增　☐ 修改　☑ 不涉及 |
| DTO / Request / Response | integration/DifyDatasetResponse.java | ☑ 新增　☐ 修改 |
| DTO / Request / Response | integration/DifyDocumentResponse.java | ☑ 新增　☐ 修改 |
| DTO / Request / Response | integration/DifyCreateDocumentRequest.java | ☑ 新增　☐ 修改 |
| DO | | ☐ 新增　☐ 修改　☑ 不涉及 |
| Mapper + XML | | ☐ 新增　☐ 修改　☑ 不涉及 |
| integration | integration/DifyKnowledgeClient.java | ☑ 新增　☐ 修改 |
| Config | integration/config/DifyApiConfig.java | ☑ 新增　☐ 修改 |

### ai-gateway
| 类型 | 文件 | 新增/修改 |
|---|---|---|
| Filter | | ☐ 新增　☐ 修改　☑ 不涉及 |
| Config | | ☐ 新增　☐ 修改　☑ 不涉及 |
| Error | | ☐ 新增　☐ 修改　☑ 不涉及 |

### 数据库
- [ ] 新增 DDL
- [ ] 修改表结构
- [☑] 不涉及

## 🔗 调用层级图

```
┌──────────────────────────────────────────────────────────────────┐
│                     Dify API 调用关系                             │
│                                                                    │
│  Biz层 (KnowledgeSyncBiz)                                         │
│    │                                                               │
│    └──→ DifyKnowledgeClient (integration 层)                      │
│              │                                                     │
│              ├── createDataset(name)                               │
│              │     POST /v1/datasets                               │
│              │     Header: Authorization: Bearer {apiKey}          │
│              │     Body: { "name": "xxx", "permission": "only_me" }│
│              │     → DifyDatasetResponse { id, name }              │
│              │                                                     │
│              ├── createDocumentByText(datasetId, request)          │
│              │     POST /v1/datasets/{datasetId}/document/         │
│              │           create_by_text                            │
│              │     Body: {                                         │
│              │       "name": "source_id值",                        │
│              │       "text": "模板拼装后的文本",                     │
│              │       "chunk_mode": "automatic",                    │
│              │       "indexing_technique": "high_quality"          │
│              │     }                                               │
│              │     → DifyDocumentResponse { document { id, name } }│
│              │                                                     │
│              ├── deleteDocument(datasetId, documentId)              │
│              │     DELETE /v1/datasets/{datasetId}/documents/{docId}│
│              │     → 200 OK                                        │
│              │                                                     │
│  所有调用经过:                                                      │
│    ┌─ RetryTemplate (429 重试，最多 3 次，间隔 200ms) ──┐          │
│    └─ RestTemplate (connect-timeout=5s, read-timeout=30s) ─┘      │
└──────────────────────────────────────────────────────────────────┘
```

## 📝 核心伪代码

### DifyApiConfig

```java
@Configuration
@ConfigurationProperties(prefix = "dify.api")
@Data
public class DifyApiConfig {

    private String baseUrl;
    private String apiKey;          // Jasypt 加密
    private int connectTimeout = 5000;
    private int readTimeout = 30000;
    private int retryMaxAttempts = 3;
    private long retryInterval = 200;  // ms
    private String datasetPrefix;
    private String embeddingModel;

    @Bean
    public RestTemplate difyRestTemplate() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connectTimeout);
        factory.setReadTimeout(readTimeout);
        return new RestTemplate(factory);
    }
}
```

### DifyKnowledgeClient

```java
@Component @Slf4j
public class DifyKnowledgeClient {

    @Resource
    private RestTemplate difyRestTemplate;

    @Resource
    private DifyApiConfig difyApiConfig;

    /** 创建知识库 */
    public DifyDatasetResponse createDataset(String name) {
        String url = difyApiConfig.getBaseUrl() + "/datasets";
        HttpHeaders headers = buildHeaders();
        Map<String, Object> body = new HashMap<>();
        body.put("name", name);
        body.put("permission", "only_me");

        return executeWithRetry(url, HttpMethod.POST, headers, body, DifyDatasetResponse.class);
    }

    /** 创建文档（文本推送）— 同步核心接口 */
    public DifyDocumentResponse createDocumentByText(String datasetId, String documentName,
                                                      String text, String chunkMode,
                                                      String separator, Integer maxTokens,
                                                      String indexingTechnique) {
        String url = difyApiConfig.getBaseUrl() + "/datasets/" + datasetId + "/document/create_by_text";
        HttpHeaders headers = buildHeaders();

        Map<String, Object> data = new HashMap<>();
        data.put("name", documentName);
        data.put("text", text);
        data.put("indexing_technique", indexingTechnique);

        // 分块配置
        Map<String, Object> processRule = new HashMap<>();
        Map<String, Object> rules = new HashMap<>();
        rules.put("chunk_mode", chunkMode);
        if ("custom".equals(chunkMode)) {
            rules.put("separator", separator);
            rules.put("max_tokens", maxTokens);
        }
        processRule.put("rules", rules);
        data.put("process_rule", processRule);

        return executeWithRetry(url, HttpMethod.POST, headers, data, DifyDocumentResponse.class);
    }

    /** 删除文档 */
    public void deleteDocument(String datasetId, String documentId) {
        String url = difyApiConfig.getBaseUrl() + "/datasets/" + datasetId + "/documents/" + documentId;
        HttpHeaders headers = buildHeaders();
        executeWithRetry(url, HttpMethod.DELETE, headers, null, Void.class);
    }

    /** 带重试的 HTTP 调用（429 自动重试） */
    private <T> T executeWithRetry(String url, HttpMethod method, HttpHeaders headers,
                                    Object body, Class<T> responseType) {
        int attempts = 0;
        while (true) {
            try {
                attempts++;
                HttpEntity<?> entity = new HttpEntity<>(body, headers);
                ResponseEntity<T> response = difyRestTemplate.exchange(url, method, entity, responseType);

                if (response.getStatusCode().is2xxSuccessful()) {
                    return response.getBody();
                }
                throw new BusinessException("Dify API 返回非200状态: " + response.getStatusCode());

            } catch (HttpClientErrorException.TooManyRequests e) {
                // 429 限流 → 重试
                if (attempts >= difyApiConfig.getRetryMaxAttempts()) {
                    log.error("[Dify] API 限流，重试耗尽 url={}", url);
                    throw new BusinessException("Dify API 限流，重试失败");
                }
                log.warn("[Dify] API 限流，第{}次重试 url={}", attempts, url);
                sleep(difyApiConfig.getRetryInterval());

            } catch (ResourceAccessException e) {
                // 连接超时 / 读超时
                log.error("[Dify] 连接异常 url={}, error={}", url, e.getMessage());
                throw new BusinessException("Dify API 连接超时");

            } catch (HttpClientErrorException | HttpServerErrorException e) {
                // 4xx / 5xx 其他错误
                log.error("[Dify] API 错误 url={}, status={}, body={}", url, e.getStatusCode(), e.getResponseBodyAsString());
                throw new BusinessException("Dify API 调用失败: " + e.getStatusCode());
            }
        }
    }

    private HttpHeaders buildHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("Authorization", "Bearer " + difyApiConfig.getApiKey());
        return headers;
    }
}
```

### DifyDocumentResponse

```java
@Data
public class DifyDocumentResponse {
    private DocumentInfo document;

    @Data
    public static class DocumentInfo {
        private String id;           // dify_document_id
        private String name;         // 文档名（= source_id）
        private String status;       // waiting / indexing / completed / error
    }
}
```

## ⚠️ 必须遵守的规范
- 分层规范 → `.ai-harness/01_arch_overview.md`
- 编码规范 → `.ai-harness/02_code_std.md`
- 接口规范 → `.ai-harness/03_api_std.md`
- 技术规约 → `.ai-harness/04_tech_std.md`
- 业务约束 → `.ai-harness/05_biz_limit.md`
- 生成模板 → `.ai-harness/06_ai_constraint.md`

## ✅ 验收标准（AI 必须全部完成）
- [ ] DifyKnowledgeClient 放在 integration 层，不被 Service 直接绕过
- [ ] API Key 通过 Apollo 配置注入，不硬编码，不记录日志原文
- [ ] HTTP 超时设置合理（connect 5s / read 30s）
- [ ] 限流重试最多 3 次，批次间隔 200ms（Apollo 可配）
- [ ] 异常处理：Dify API 错误转为 BusinessException，不暴露原始堆栈
- [ ] 日志输出（@Slf4j 占位符，不拼接字符串）
- [ ] 敏感信息不暴露（不记录 API Key / Token 原文）
- [ ] 无魔法值（超时/重试次数用常量或 Apollo 配置）
- [ ] Harness 代码未修改
