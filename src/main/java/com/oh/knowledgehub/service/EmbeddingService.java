package com.oh.knowledgehub.service;

import com.oh.knowledgehub.config.KbProperties;
import com.oh.knowledgehub.service.embedding.BertTokenizer;
import com.oh.knowledgehub.service.embedding.VectorIndexManager;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.nio.LongBuffer;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Embedding 服务 — 本地 ONNX 模型 (bge-small-zh-v1.5) + Java 向量索引
 *
 * <p>模型输出 512 维向量（已归一化）。所有调用只能由 KbRetrievalGateway 发起。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EmbeddingService {

    private final KbProperties kbProperties;
    private final VectorIndexManager vectorIndexManager;

    private ai.onnxruntime.OrtEnvironment ortEnv;
    private ai.onnxruntime.OrtSession ortSession;
    private BertTokenizer tokenizer;
    private boolean modelReady = false;
    private int dimension = 512;

    @PostConstruct
    void init() {
        try {
            Path modelPath = Path.of(kbProperties.getEmbedding().getModelPath());
            Path tokenizerPath = Path.of(kbProperties.getEmbedding().getTokenizerPath());
            dimension = kbProperties.getEmbedding().getDimension();

            // 加载 BERT tokenizer（纯 Java，无中文路径限制）
            Path vocabPath = tokenizerPath.resolveSibling("vocab.txt");
            if (Files.exists(vocabPath)) {
                tokenizer = new BertTokenizer(vocabPath);
                log.info("BertTokenizer loaded from {}", vocabPath.getFileName());
            } else {
                log.warn("vocab.txt not found at {}", vocabPath.toAbsolutePath());
            }

            // 加载 ONNX 模型
            if (Files.exists(modelPath) && tokenizer != null) {
                ortEnv = ai.onnxruntime.OrtEnvironment.getEnvironment();
                ortSession = ortEnv.createSession(modelPath.toAbsolutePath().toString(),
                        new ai.onnxruntime.OrtSession.SessionOptions());
                modelReady = true;
                long modelSize = Files.size(modelPath) / 1024 / 1024;
                long dataSize = 0;
                Path dataPath = modelPath.resolveSibling("model.onnx.data");
                if (Files.exists(dataPath)) {
                    dataSize = Files.size(dataPath) / 1024 / 1024;
                }
                log.info("ONNX model loaded: {} ({} MB + {} MB, dim={})",
                        modelPath.getFileName(), modelSize, dataSize, dimension);
            } else {
                log.warn("Model/tokenizer not found at {}, embedding will use fallback",
                        modelPath.toAbsolutePath());
            }
        } catch (Exception e) {
            log.warn("Failed to load ONNX model: {}", e.getMessage());
        }
    }

    /**
     * 文本 → 归一化向量
     */
    public float[] embed(String text) {
        if (!modelReady || ortSession == null || tokenizer == null) {
            return fallbackEmbed(text);
        }

        try {
            // 1. 分词
            long[] rawIds = tokenizer.tokenize(text, 512);

            // 2. 填充到 512（模型以固定长度导出）
            long[] inputIds = new long[512];
            long[] attentionMask = new long[512];
            int actualLen = Math.min(rawIds.length, 512);
            for (int i = 0; i < actualLen; i++) {
                inputIds[i] = rawIds[i];
                attentionMask[i] = 1;
            }
            // 剩余部分默认 0（padId）和 0（mask）—— 已初始化为 0

            // 3. 创建 ONNX 输入张量 (1, 512)
            long[] shape = new long[]{1, 512};
            var inputIdsTensor = ai.onnxruntime.OnnxTensor.createTensor(
                    ortEnv, LongBuffer.wrap(inputIds), shape);
            var maskTensor = ai.onnxruntime.OnnxTensor.createTensor(
                    ortEnv, LongBuffer.wrap(attentionMask), shape);

            // 3. 推理
            var result = ortSession.run(
                    java.util.Map.of("input_ids", inputIdsTensor, "attention_mask", maskTensor));

            // 4. 取 last_hidden_state: shape (1, 512, dim)
            var output = (ai.onnxruntime.OnnxTensor) result.get("last_hidden_state").get();
            float[] allData = new float[512 * dimension];
            output.getFloatBuffer().get(allData);

            // 5. Mean pooling（跳过 padding 位）
            float[] pooled = new float[dimension];
            int validTokens = 0;
            for (int t = 0; t < 512; t++) {
                if (attentionMask[t] == 0) continue;
                validTokens++;
                for (int d = 0; d < dimension; d++) {
                    pooled[d] += allData[t * dimension + d];
                }
            }
            if (validTokens > 0) {
                for (int d = 0; d < dimension; d++) {
                    pooled[d] /= validTokens;
                }
            }

            // 6. L2 归一化
            double sum = 0;
            for (float v : pooled) sum += v * v;
            double norm = Math.sqrt(sum);
            if (norm > 1e-10) {
                for (int i = 0; i < dimension; i++) {
                    pooled[i] /= norm;
                }
            }

            inputIdsTensor.close();
            maskTensor.close();
            result.close();

            return pooled;

        } catch (Exception e) {
            log.warn("ONNX inference failed: {}", e.getMessage());
            return fallbackEmbed(text);
        }
    }

    private float[] fallbackEmbed(String text) {
        float[] v = new float[dimension];
        int hash = text.hashCode();
        for (int i = 0; i < v.length; i++) {
            v[i] = (float) Math.sin(i * 0.1 + hash * 0.001);
        }
        double norm = 0;
        for (float x : v) norm += x * x;
        norm = Math.sqrt(norm);
        if (norm > 1e-10) {
            for (int i = 0; i < v.length; i++) v[i] /= norm;
        }
        return v;
    }

    public VectorIndexManager.SearchResult searchSimilar(float[] vector, int topK) {
        return vectorIndexManager.search(vector, topK);
    }

    public void insertVector(float[] vector, Long docId) {
        vectorIndexManager.add(docId, vector);
    }

    public void removeVector(Long docId) {
        vectorIndexManager.remove(docId);
    }
}
