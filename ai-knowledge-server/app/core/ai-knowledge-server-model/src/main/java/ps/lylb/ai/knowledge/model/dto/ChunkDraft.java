package ps.lylb.ai.knowledge.model.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * 知识块草稿（ChunkSplitter 渲染产物，未落库）
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ChunkDraft implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 信息单元标识（basic/efficacy/promotion/main） */
    private String key;

    /** 块序号（0 起，保序） */
    private int index;

    /** 块标题 */
    private String title;

    /** 块文本 */
    private String text;

    /**
     * 块哈希：md5(文本归一化 + 元数据JSON)——文本或元数据任一变更即视为块变更
     */
    public String hashOf(String metadataJson) {
        String normalized = text == null ? "" : text.trim();
        String meta = metadataJson == null ? "" : metadataJson.trim();
        return md5Hex(normalized + "|" + meta);
    }

    private static String md5Hex(String content) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] digest = md.digest(content.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(String.format("%02x", b & 0xff));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException("MD5计算失败", e);
        }
    }
}
