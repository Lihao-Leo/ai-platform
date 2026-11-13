package ps.lylb.ai.guide.biz.sensitive;

import cn.hutool.dfa.WordTree;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import ps.lylb.ai.guide.biz.config.RuleCacheManager;

import javax.annotation.Resource;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 敏感词过滤（L1）
 * 词表 DB 配置驱动（ews_ai_sensitive_word，经 RuleCacheManager 热缓存，30s/手动刷新），
 * yml 词表作为兜底补充；hutool DFA 词树匹配。
 */
@Slf4j
@Service
public class SensitiveWordFilter {

    /** yml 兜底词表（逗号分隔；DB 词表为主，此配置可用于紧急拦截） */
    @Value("${guide.sensitive.words:}")
    private String words;

    @Resource
    private RuleCacheManager ruleCacheManager;

    /** 词树版本号（词表变更后重建） */
    private volatile long treeVersion = -1;

    private volatile WordTree wordTree = new WordTree();

    private volatile int wordCount = 0;

    /**
     * 过滤检测（词树懒重建：词表版本变化时重建一次）
     */
    public List<String> filter(String content) {
        if (!StringUtils.hasText(content)) {
            return Collections.emptyList();
        }
        ensureTree();
        return wordTree.matchAll(content, -1, false, false);
    }

    /**
     * 词树构建：DB 词表（主）+ yml 词表（兜底）
     */
    private synchronized void ensureTree() {
        List<String> dbWords = ruleCacheManager.getSensitiveWords();
        long version = ruleCacheManager.getLastRefreshTime();
        if (version == treeVersion) {
            return;
        }
        Set<String> wordSet = new HashSet<>(dbWords);
        if (StringUtils.hasText(words)) {
            wordSet.addAll(Arrays.asList(words.split(",")));
        }
        wordSet.removeIf(w -> !StringUtils.hasText(w));
        WordTree tree = new WordTree();
        tree.addWords(wordSet);
        this.wordTree = tree;
        this.wordCount = wordSet.size();
        this.treeVersion = version;
        log.info("敏感词词树加载完成: count={}", wordCount);
    }

    public int getWordCount() {
        ensureTree();
        return wordCount;
    }
}
