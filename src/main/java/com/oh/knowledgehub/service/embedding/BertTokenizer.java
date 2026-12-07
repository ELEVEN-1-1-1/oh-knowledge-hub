package com.oh.knowledgehub.service.embedding;

import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * BERT WordPiece 分词器 —— 读取 vocab.txt，纯 Java 实现。
 * <p>
 * 中文按字切分，英文执行 WordPiece 算法。</p>
 */
@Slf4j
public class BertTokenizer {

    private final Map<String, Integer> vocab = new LinkedHashMap<>();
    private int unkId;
    private int clsId;
    private int sepId;
    private int padId;

    public BertTokenizer(Path vocabPath) throws IOException {
        List<String> lines = Files.readAllLines(vocabPath);
        for (int i = 0; i < lines.size(); i++) {
            String token = lines.get(i).trim();
            if (token.isEmpty()) continue;
            int spaceIdx = token.indexOf(' ');
            if (spaceIdx > 0) token = token.substring(0, spaceIdx);
            vocab.put(token, i);
        }

        unkId = vocab.getOrDefault("[UNK]", 100);
        clsId = vocab.getOrDefault("[CLS]", 101);
        sepId = vocab.getOrDefault("[SEP]", 102);
        padId = vocab.getOrDefault("[PAD]", 0);

        log.info("BertTokenizer loaded: {} tokens, [UNK]={}", vocab.size(), unkId);
    }

    /** 文本 → token ID 列表（已包含 [CLS] 和 [SEP]） */
    public long[] tokenize(String text) {
        List<String> rawTokens = tokenizeBasic(text);
        List<Integer> ids = new ArrayList<>();
        ids.add(clsId);
        for (String token : rawTokens) {
            ids.addAll(wordPiece(token));
        }
        ids.add(sepId);
        return ids.stream().mapToLong(i -> i).toArray();
    }

    /** 生成 attention mask */
    public long[] attentionMask(long[] tokenIds, int maxLen) {
        long[] mask = new long[maxLen];
        for (int i = 0; i < Math.min(tokenIds.length, maxLen); i++) mask[i] = 1;
        return mask;
    }

    /** 文本 → token ID，带截断 */
    public long[] tokenize(String text, int maxLen) {
        long[] ids = tokenize(text);
        if (ids.length <= maxLen) return ids;
        long[] truncated = new long[maxLen];
        truncated[0] = ids[0];              // [CLS]
        System.arraycopy(ids, 1, truncated, 1, maxLen - 2);
        truncated[maxLen - 1] = ids[ids.length - 1];  // [SEP]
        return truncated;
    }

    // ────── 底层 ──────

    private List<String> tokenizeBasic(String text) {
        List<String> tokens = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (isChinese(c) || isPunctuation(c) || Character.isWhitespace(c)) {
                if (current.length() > 0) {
                    tokens.add(current.toString().toLowerCase());
                    current = new StringBuilder();
                }
                if (!Character.isWhitespace(c)) tokens.add(String.valueOf(c));
            } else {
                current.append(c);
            }
        }
        if (current.length() > 0) tokens.add(current.toString().toLowerCase());
        return tokens;
    }

    private List<Integer> wordPiece(String token) {
        List<Integer> ids = new ArrayList<>();
        Integer id = vocab.get(token);
        if (id != null) { ids.add(id); return ids; }

        String remaining = token;
        while (!remaining.isEmpty()) {
            String sub = remaining;
            Integer subId = null;
            while (!sub.isEmpty()) {
                subId = (sub.length() == remaining.length())
                        ? vocab.get(sub) : vocab.get("##" + sub);
                if (subId != null) break;
                sub = sub.substring(0, sub.length() - 1);
            }
            if (subId != null) {
                ids.add(subId);
                remaining = remaining.substring(sub.length());
            } else {
                ids.add(unkId);
                break;
            }
        }
        return ids;
    }

    private boolean isChinese(char c) {
        return (c >= 0x4E00 && c <= 0x9FFF) || (c >= 0x3400 && c <= 0x4DBF)
                || (c >= 0x2F800 && c <= 0x2FA1F) || (c >= 0xF900 && c <= 0xFAFF);
    }

    private boolean isPunctuation(char c) {
        if ((c >= '!' && c <= '/') || (c >= ':' && c <= '@')
                || (c >= '[' && c <= '`') || (c >= '{' && c <= '~')) return true;
        return (c >= 0x2000 && c <= 0x206F) || (c >= 0x3000 && c <= 0x303F)
                || (c >= 0xFF00 && c <= 0xFFEF);
    }
}
