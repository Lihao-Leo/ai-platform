package ps.lylb.ai.knowledge.biz.chunk;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ps.lylb.ai.knowledge.model.dto.ChunkDraft;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 信息单元分块器单测
 */
class ChunkSplitterTest {

    private ChunkSplitter splitter;

    @BeforeEach
    void setUp() {
        splitter = new ChunkSplitter();
    }

    private static final String TEMPLATES_JSON = "[" +
            "{\"key\":\"basic\",\"title\":\"基础信息\",\"template\":\"商品：{NAME} 品牌：{BRAND}\"}," +
            "{\"key\":\"efficacy\",\"title\":\"成分功效\",\"template\":\"功效：{EFFICACY} 适合：{SKIN}\"}]";

    @Test
    void splitIntoMultipleChunks() {
        List<ChunkDraft> drafts = splitter.split(TEMPLATES_JSON, "回退模板",
                tpl -> tpl.replace("{NAME}", "焕活面霜").replace("{BRAND}", "泊蕊")
                        .replace("{EFFICACY}", "保湿").replace("{SKIN}", "干皮"));
        assertEquals(2, drafts.size());
        assertEquals("basic", drafts.get(0).getKey());
        assertEquals(0, drafts.get(0).getIndex());
        assertEquals("商品：焕活面霜 品牌：泊蕊", drafts.get(0).getText());
        assertEquals("efficacy", drafts.get(1).getKey());
        assertEquals(1, drafts.get(1).getIndex());
    }

    @Test
    void fallbackToMainWhenNoTemplates() {
        List<ChunkDraft> drafts = splitter.split(null, "整文档模板内容",
                tpl -> "整文档模板内容");
        assertEquals(1, drafts.size());
        assertEquals(ChunkSplitter.MAIN_CHUNK_KEY, drafts.get(0).getKey());
        assertEquals("整文档模板内容", drafts.get(0).getText());
    }

    @Test
    void emptyChunksSkipped() {
        String json = "[{\"key\":\"a\",\"title\":\"A\",\"template\":\"{X}\"}," +
                "{\"key\":\"b\",\"title\":\"B\",\"template\":\"固定内容\"}]";
        List<ChunkDraft> drafts = splitter.split(json, null, tpl -> tpl.replace("{X}", ""));
        assertEquals(1, drafts.size());
        assertEquals("b", drafts.get(0).getKey());
    }

    @Test
    void invalidJsonFallsBack() {
        List<ChunkDraft> drafts = splitter.split("{invalid", "回退", tpl -> tpl);
        assertEquals(1, drafts.size());
        assertEquals(ChunkSplitter.MAIN_CHUNK_KEY, drafts.get(0).getKey());
    }

    @Test
    void emptyEverythingReturnsEmptyList() {
        List<ChunkDraft> drafts = splitter.split(null, null, tpl -> tpl);
        assertTrue(drafts.isEmpty());
    }

    @Test
    void chunkHashChangesWithTextAndMetadata() {
        ChunkDraft draft = new ChunkDraft("basic", 0, "标题", "文本A");
        String h1 = draft.hashOf("{\"status\":\"ON_SALE\"}");
        String h2 = draft.hashOf("{\"status\":\"ON_SALE\"}");
        String h3 = draft.hashOf("{\"status\":\"OFF_SALE\"}");
        ChunkDraft changed = new ChunkDraft("basic", 0, "标题", "文本B");
        assertEquals(h1, h2);
        assertTrue(!h1.equals(h3));
        assertTrue(!h1.equals(changed.hashOf("{\"status\":\"ON_SALE\"}")));
    }
}
