package com.oh.knowledgehub.config;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.oh.knowledgehub.config.auth.AesEncryptor;
import com.oh.knowledgehub.config.KbProperties;
import com.oh.knowledgehub.entity.KbOrgDoc;
import com.oh.knowledgehub.entity.KbPersonalDoc;
import com.oh.knowledgehub.entity.LlmConfig;
import com.oh.knowledgehub.entity.User;
import com.oh.knowledgehub.llm.LlmClient;
import com.oh.knowledgehub.mapper.KbOrgDocMapper;
import com.oh.knowledgehub.mapper.KbPersonalDocMapper;
import com.oh.knowledgehub.mapper.LlmConfigMapper;
import com.oh.knowledgehub.mapper.UserMapper;
import com.oh.knowledgehub.service.EmbeddingService;
import com.oh.knowledgehub.service.embedding.VectorIndexManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class DataInitializer implements CommandLineRunner {

    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final LlmConfigMapper llmConfigMapper;
    private final KbProperties kbProperties;
    private final LlmClient claudeClient;
    private final EmbeddingService embeddingService;
    private final VectorIndexManager vectorIndexManager;
    private final KbPersonalDocMapper personalDocMapper;
    private final KbOrgDocMapper orgDocMapper;

    @Override
    public void run(String... args) {
        // 创建默认用户 admin/admin123
        User admin = userMapper.findByUsername("admin");
        if (admin == null) {
            admin = new User();
            admin.setUsername("admin");
            admin.setPasswordHash(passwordEncoder.encode("admin123"));
            admin.setRole("ADMIN");
            userMapper.insert(admin);
            log.info("Created default user: admin (id={})", admin.getId());
        }

        // 加载持久化的 LLM 配置
        LlmConfig saved = llmConfigMapper.findByUserId(admin.getId());
        if (saved != null) {
            try {
                String apiKey = AesEncryptor.decrypt(saved.getApiKeyEncrypted());
                kbProperties.setLlmProvider(saved.getProvider());
                String apiType = saved.getApiType() != null ? saved.getApiType() : "openai";
                claudeClient.reconfigure(saved.getProvider(), apiType, apiKey, saved.getBaseUrl());
                log.info("Loaded persisted LLM config for user {}: provider={}", admin.getId(), saved.getProvider());
            } catch (Exception e) {
                log.warn("Failed to load LLM config: {}", e.getMessage());
            }
        }

        // 启动时重建 FAISS 索引
        rebuildFaissIndex();
    }

    private void rebuildFaissIndex() {
        List<VectorIndexManager.DocVector> docs = new ArrayList<>();

        // 加载个人文档
        List<KbPersonalDoc> personalDocs = personalDocMapper.selectList(
                Wrappers.lambdaQuery(KbPersonalDoc.class)
                        .eq(KbPersonalDoc::getStatus, "PUBLISHED"));
        for (KbPersonalDoc doc : personalDocs) {
            if (doc.getContentMd() == null || doc.getContentMd().isBlank()) continue;
            float[] vector = embeddingService.embed(doc.getContentMd());
            docs.add(new VectorIndexManager.DocVector(doc.getId(), vector));
        }

        // 加载组织文档
        List<KbOrgDoc> orgDocs = orgDocMapper.selectList(
                Wrappers.lambdaQuery(KbOrgDoc.class).eq(KbOrgDoc::getDeleted, 0));
        for (KbOrgDoc doc : orgDocs) {
            if (doc.getContentMd() == null || doc.getContentMd().isBlank()) continue;
            float[] vector = embeddingService.embed(doc.getContentMd());
            docs.add(new VectorIndexManager.DocVector(doc.getId(), vector));
        }

        vectorIndexManager.rebuildAll(docs);
        log.info("VectorIndex rebuilt: {} docs", docs.size());
    }
}
