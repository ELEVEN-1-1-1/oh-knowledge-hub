package com.oh.knowledgehub.service.embedding;

import com.oh.knowledgehub.config.KbProperties;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/**
 * 全局向量索引管理（基于纯 Java FlatVectorIndex）。
 * <p>
 * 单索引，不再按 workspace 分片。持久化为 .vecidx 文件，重启时加载。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class VectorIndexManager {

    private final KbProperties kbProperties;
    private volatile FlatVectorIndex index;
    private volatile boolean loaded = false;

    private FlatVectorIndex getOrCreate(int dimension) {
        if (index != null) return index;
        synchronized (this) {
            if (index != null) return index;
            Path file = indexFile();
            try {
                FlatVectorIndex loaded = FlatVectorIndex.load(file);
                if (loaded != null) {
                    log.info("Loaded VectorIndex from file ({} vectors)", loaded.size());
                    index = loaded;
                    this.loaded = true;
                    return loaded;
                }
            } catch (Exception e) {
                log.warn("Failed to load VectorIndex, rebuilding: {}", e.getMessage());
            }
            index = new FlatVectorIndex(dimension);
            this.loaded = true;
            log.info("Created new VectorIndex (dim={})", dimension);
            return index;
        }
    }

    public synchronized void add(long docId, float[] vector) {
        FlatVectorIndex idx = getOrCreate(vector.length);
        idx.add((int) docId, vector);
        log.debug("Added vector for doc {} (total: {})", docId, idx.size());
    }

    public void remove(long docId) {
        if (index == null) return;
        boolean removed = index.remove((int) docId);
        if (removed) {
            log.debug("Removed vector for doc {} (total: {})", docId, index.size());
        }
    }

    public synchronized void rebuildAll(List<DocVector> docs) {
        if (docs.isEmpty()) {
            index = null;
            return;
        }
        int dim = docs.get(0).vector().length;
        FlatVectorIndex idx = new FlatVectorIndex(dim);

        List<Integer> ids = new ArrayList<>(docs.size());
        List<float[]> vecs = new ArrayList<>(docs.size());
        for (DocVector doc : docs) {
            ids.add((int) doc.docId());
            vecs.add(doc.vector());
        }
        idx.addAll(ids, vecs);
        index = idx;
        saveToDisk();
        log.info("Rebuilt VectorIndex ({} vectors)", docs.size());
    }

    public SearchResult search(float[] vector, int topK) {
        if (index == null || index.size() == 0) {
            return new SearchResult(new long[0], new float[0]);
        }

        int k = Math.min(topK, index.size());
        List<FlatVectorIndex.SearchResult> raw = index.search(vector, k);

        long[] docIds = new long[raw.size()];
        float[] scores = new float[raw.size()];
        for (int i = 0; i < raw.size(); i++) {
            docIds[i] = raw.get(i).docId();
            scores[i] = raw.get(i).score();
        }
        return new SearchResult(docIds, scores);
    }

    public String size() {
        return index == null ? "none" : String.valueOf(index.size());
    }

    @PreDestroy
    public void shutdown() {
        saveToDisk();
        log.info("VectorIndex saved on shutdown");
    }

    private void saveToDisk() {
        if (index == null) return;
        try {
            Path file = indexFile();
            index.save(file);
        } catch (IOException e) {
            log.warn("Failed to save VectorIndex: {}", e.getMessage());
        }
    }

    private Path indexFile() {
        return Path.of(kbProperties.getEmbedding().getVectorIndexDir(), "index.vecidx");
    }

    public record DocVector(long docId, float[] vector) {}
    public record SearchResult(long[] docIds, float[] scores) {}
}
