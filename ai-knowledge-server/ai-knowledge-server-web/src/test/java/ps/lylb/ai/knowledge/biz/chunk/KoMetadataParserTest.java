package ps.lylb.ai.knowledge.biz.chunk;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ps.lylb.ai.knowledge.model.dto.KoMetadata;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * KO 元数据解析器单测
 */
class KoMetadataParserTest {

    private KoMetadataParser parser;

    @BeforeEach
    void setUp() {
        parser = new KoMetadataParser();
    }

    private static final String TEMPLATE_JSON = "{" +
            "\"brand\":\"{BRAND_ID}\"," +
            "\"category\":\"{CATEGORY}\"," +
            "\"store_scope\":\"{STORES}\"," +
            "\"status\":\"{STATUS}\"" +
            "}";

    @Test
    void parseAndRenderFields() {
        KoMetadata metadata = parser.parse(TEMPLATE_JSON,
                tpl -> tpl.replace("{BRAND_ID}", "泊蕊").replace("{CATEGORY}", "面霜")
                        .replace("{STORES}", "S001,S002").replace("{STATUS}", "进行中"));
        assertNotNull(metadata);
        assertEquals("泊蕊", metadata.getBrand());
        assertEquals("面霜", metadata.getCategory());
        assertEquals("S001,S002", metadata.getStoreScope());
        assertEquals("进行中", metadata.getStatus());
    }

    @Test
    void emptyStoreScopeDefaultsToAll() {
        KoMetadata metadata = parser.parse(TEMPLATE_JSON,
                tpl -> tpl.replace("{BRAND_ID}", "").replace("{CATEGORY}", "")
                        .replace("{STORES}", "").replace("{STATUS}", ""));
        assertEquals("*", metadata.getStoreScope());
    }

    @Test
    void nullTemplateReturnsNull() {
        assertNull(parser.parse(null, tpl -> tpl));
        assertNull(parser.parse("", tpl -> tpl));
    }

    @Test
    void statusWhitelistWarnsButDoesNotThrow() {
        // 非白名单值：告警不阻断（正常返回）
        KoMetadata metadata = parser.parse(TEMPLATE_JSON,
                tpl -> tpl.replace("{BRAND_ID}", "b").replace("{CATEGORY}", "c")
                        .replace("{STORES}", "*").replace("{STATUS}", "未知状态值"));
        assertEquals("未知状态值", metadata.getStatus());
    }

    @Test
    void whitelistValuesAccepted() {
        for (String status : new String[]{"ON_SALE", "ONGOING", "已结束", "进行中"}) {
            KoMetadata metadata = parser.parse(TEMPLATE_JSON,
                    tpl -> tpl.replace("{BRAND_ID}", "b").replace("{CATEGORY}", "c")
                            .replace("{STORES}", "*").replace("{STATUS}", status));
            assertEquals(status, metadata.getStatus());
        }
    }

    @Test
    void toJsonRoundTrip() {
        KoMetadata metadata = new KoMetadata();
        metadata.setBrand("泊蕊");
        metadata.setStatus("ON_SALE");
        String json = parser.toJson(metadata);
        assertTrue(json.contains("泊蕊"));
        KoMetadata parsed = com.alibaba.fastjson.JSON.parseObject(json, KoMetadata.class);
        assertEquals("泊蕊", parsed.getBrand());
    }
}
