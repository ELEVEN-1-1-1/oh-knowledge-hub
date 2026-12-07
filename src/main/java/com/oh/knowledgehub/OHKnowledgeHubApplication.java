package com.oh.knowledgehub;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 伴生式研发知识中枢 — Spring Boot 启动类
 *
 * <p>核心能力：
 * <ul>
 *   <li>无感捕捉 — 聊天框旁路监听，自动析出可沉淀知识</li>
 *   <li>严格分流 — 按 Workspace 硬隔离，跨区必须显式建桥</li>
 *   <li>扩散性建议 — 看 A 文档时主动联想底层原理与跨区资产</li>
 *   <li>整编流水线 — 五步工整将原始对话转为结构化知识</li>
 *   <li>工作流引擎 — DAG 节点编排，可视化拖拽</li>
 *   <li>知识图谱 — 力导向 + 二度扩散 + 时间轴回放</li>
 * </ul>
 *
 * @author OH-Knowledge-Team
 * @version 0.3.0
 */
@SpringBootApplication
@EnableAsync
@EnableScheduling
@EnableConfigurationProperties
public class OHKnowledgeHubApplication {

    public static void main(String[] args) {
        SpringApplication.run(OHKnowledgeHubApplication.class, args);
    }
}
