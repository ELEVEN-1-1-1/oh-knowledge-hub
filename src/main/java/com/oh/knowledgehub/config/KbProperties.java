package com.oh.knowledgehub.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 伴生式知识中枢业务配置，映射 application.yml 中 oh.kb.* 命名空间
 */
@Data
@Component//生命周期就交给了 Spring。当你系统里的其他地方需要用到这个类时，不需要自己去 new 它，Spring 会自动帮你把它“注入”进去
@ConfigurationProperties(prefix = "oh.kb")//它的核心作用是：将外部配置文件（如 application.yml 或 application.properties）中以 oh.kb 开头的配置项，
// 批量且自动地“注入”到当前 Java 类的属性中
public class KbProperties {

    private String llmProvider = "claude"; // claude | deepseek

    private Claude claude = new Claude();
    private Deepseek deepseek = new Deepseek();
    private Milvus milvus = new Milvus();//字典,向量库
    private Neo4j neo4j = new Neo4j();
    private Minio minio = new Minio();//对象存储服务器
    private Curation curation = new Curation();//应对策略
    private Diffuse diffuse = new Diffuse();
    private Embedding embedding = new Embedding();
    private Health health = new Health();//头脑风暴,扩散性思维


    @Data
    public static class Claude {
        private String apiKey;
        private String baseUrl = "https://api.anthropic.com";
        private String defaultModel = "claude-sonnet-4-20250514";
        private String lightModel = "claude-haiku-3-5-20241022";
        private int maxTokens = 8192;
        private double temperature = 0.3;
    }

    @Data
    public static class Milvus {
        private String host = "localhost";
        private int port = 19530;
        private String database = "oh_knowledge_hub";
        private String collectionPrefix = "oh_kb_";
    }

    @Data
    public static class Neo4j {
        private String uri = "bolt://localhost:7687";
        private String username = "neo4j";
        private String password = "password";
        private String database = "neo4j";
    }

    @Data
    public static class Minio {
        private String endpoint = "http://localhost:9000";
        private String accessKey = "minioadmin";
        private String secretKey = "minioadmin";
        private String bucket = "oh-knowledge-hub";
    }

    @Data
    public static class Curation {
        private long signalDebounceMs = 800;//信号防抖时间（毫秒）。前端点击
        private double salienceThreshold = 0.5;//显著性/核心相关度阈值
        private int idleCurationMinutes = 30;//空闲治理延迟（分钟）。业务场景： 后台定时清理/归档任务
        private double dedupThreshold = 0.92;//直译： 去重阈值（0.0 到 1.0）。
        // 业务场景： 海量知识的语义去重（De-duplication）。
        // 解释： 在知识库中，经常会有相似的内容被反复录入。系统会利用文本向量（Embedding）计算两条内容的余弦相似度。这里设置为 0.92，
        // 意味着如果新内容与已有内容的相似度高达 92% 以上，系统就会判定它们是“重复内容”，从而进行合并或拒绝写入，防止知识库变得臃肿、出现一堆车轱辘话。
    }

    @Data
    public static class Diffuse {
        private long firstItemTargetMs = 800;//业务含义：用户发完消息后，“扩散建议”（系统主动推送的相关内容）第一条应该在 800ms 内出现在前端。
        private long timeoutMs = 1500;//业务含义：如果扩散建议的召回（从知识库找相关内容）超过 1.5 秒还没出结果，直接放弃，
        private int recallTopK = 5;//只捞取相关度最高的前 5 条（Top 5）核心数据注入给大模型
    }

    @Data
    public static class Deepseek {
        private String apiKey;
        private String baseUrl = "https://api.deepseek.com";
        private String defaultModel = "deepseek-chat";
        private String lightModel = "deepseek-chat";
        private int maxTokens = 8192;
        private double temperature = 0.3;
    }

    @Data
    public static class Embedding {
        private String modelPath = "models/bge-small-zh-v1.5/model.onnx";
        private String tokenizerPath = "models/bge-small-zh-v1.5/tokenizer.json";
        private int dimension = 512;
        private String vectorIndexDir = "data/vector-index";
    }

    @Data
    public static class Health {
        /** Intervals.icu API key */
        private String intervalsApiKey;
        /** 同步 cron 表达式（暂未启用动态调度，仅作为配置占位） */
        private String syncCron = "0 0 8,20 * * ?";
    }

    @Data
    public static class Pool {
        /** 自由区文件目录 */
        private String path = "data/pool";
    }

    private Pool pool = new Pool();

    @Data
    public static class Wikidata {
        /** HTTP 代理地址，国内访问 Wikidata 需要 */
        private String proxyHost = "127.0.0.1";
        private int proxyPort = 7890;
    }

    private Wikidata wikidata = new Wikidata();
}
