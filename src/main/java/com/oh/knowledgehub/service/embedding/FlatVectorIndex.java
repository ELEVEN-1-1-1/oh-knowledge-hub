package com.oh.knowledgehub.service.embedding;

import lombok.extern.slf4j.Slf4j;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * 纯 Java 向量索引 —— 替代 FAISS IndexFlatIP。
 * <p>
 * 内存中以 ArrayList 存储向量，搜索时暴力遍历计算内积（cosine 相似度对归一化向量等价于内积）。
 * 文件持久化使用 Java 序列化。适用于单用户 KB（几千到几万条文档），不支持增量删除。</p>
 */
@Slf4j
public class FlatVectorIndex implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private final int dimension;
    private final List<float[]> vectors = new ArrayList<>();
    private final List<Integer> docIds = new ArrayList<>();

    public FlatVectorIndex(int dimension) {
        this.dimension = dimension;
    }

    /** 当前索引中的向量数 */
    public int size() {
        return vectors.size();
    }

    /** 添加一条向量 */
    public synchronized void add(int docId, float[] vector) {
        if (vector.length != dimension) {
            throw new IllegalArgumentException(
                    "vector dimension " + vector.length + " != index dimension " + dimension);
        }
        vectors.add(vector.clone());
        docIds.add(docId);
    }

    /**
     * 批量添加（替换重建用）
     */
    public synchronized void addAll(List<Integer> ids, List<float[]> vecs) {
        for (int i = 0; i < ids.size(); i++) {
            add(ids.get(i), vecs.get(i));
        }
    }

    /**
     * 搜索最相似的 topK 条
     */
    public synchronized List<SearchResult> search(float[] query, int topK) {
        if (vectors.isEmpty()) return Collections.emptyList();

        float[] scores = new float[vectors.size()];
        for (int i = 0; i < vectors.size(); i++) {
            scores[i] = dotProduct(query, vectors.get(i));
        }

        int k = Math.min(topK, scores.length);
        boolean[] used = new boolean[scores.length];
        List<SearchResult> results = new ArrayList<>(k);
        for (int round = 0; round < k; round++) {
            int best = -1;
            float bestScore = -Float.MAX_VALUE;
            for (int i = 0; i < scores.length; i++) {
                if (!used[i] && scores[i] > bestScore) {
                    bestScore = scores[i];
                    best = i;
                }
            }
            if (best >= 0) {
                used[best] = true;
                results.add(new SearchResult(docIds.get(best), bestScore));
            }
        }
        return results;
    }

    /** 移除指定文档的向量 */
    public synchronized boolean remove(int docId) {
        for (int i = 0; i < docIds.size(); i++) {
            if (docIds.get(i) == docId) {
                vectors.remove(i);
                docIds.remove(i);
                return true;
            }
        }
        return false;
    }

    /** 清空所有数据 */
    public synchronized void clear() {
        vectors.clear();
        docIds.clear();
    }

    /** 保存到文件 */
    public synchronized void save(Path path) throws IOException {
        Files.createDirectories(path.getParent());
        try (ObjectOutputStream oos = new ObjectOutputStream(
                new BufferedOutputStream(Files.newOutputStream(path)))) {
            oos.writeObject(this);
        }
        log.info("VectorIndex saved to {} ({} vectors)", path, size());
    }

    /** 从文件加载 */
    public static FlatVectorIndex load(Path path) throws IOException, ClassNotFoundException {
        if (!Files.exists(path)) return null;
        try (ObjectInputStream ois = new ObjectInputStream(
                new BufferedInputStream(Files.newInputStream(path)))) {
            FlatVectorIndex idx = (FlatVectorIndex) ois.readObject();
            log.info("VectorIndex loaded from {} ({} vectors)", path, idx.size());
            return idx;
        }
    }

    private float dotProduct(float[] a, float[] b) {
        float sum = 0;
        for (int i = 0; i < a.length; i++) {
            sum += a[i] * b[i];
        }
        return sum;
    }

    public record SearchResult(int docId, float score) implements Serializable {
    }
}
