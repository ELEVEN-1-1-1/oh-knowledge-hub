package com.oh.knowledgehub.controller;

import com.oh.knowledgehub.common.Result;
import com.oh.knowledgehub.entity.KbPersonalDoc;
import com.oh.knowledgehub.entity.SystemChangelog;
import com.oh.knowledgehub.mapper.KbPersonalDocMapper;
import com.oh.knowledgehub.mapper.SystemChangelogMapper;
import com.oh.knowledgehub.service.EmbeddingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/changelog")
@RequiredArgsConstructor
public class ChangelogController {

    private final SystemChangelogMapper changelogMapper;
    private final EmbeddingService embeddingService;
    private final KbPersonalDocMapper personalDocMapper;

    @GetMapping
    public Result<List<SystemChangelog>> list() {
        List<SystemChangelog> list = changelogMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<SystemChangelog>()
                        .orderByDesc(SystemChangelog::getDeployedAt)
        );
        return Result.ok(list);
    }

    @PostMapping
    public Result<?> create(@RequestBody Map<String, String> body) {
        // 1. 写入 changelog
        SystemChangelog changelog = new SystemChangelog();
        changelog.setType(body.get("type"));
        changelog.setTitle(body.get("title"));
        changelog.setDescription(body.get("description"));
        changelog.setFilesChanged(body.get("filesChanged"));
        changelog.setCommitHash(body.get("commitHash"));
        changelog.setDeployedAt(LocalDateTime.now());
        changelogMapper.insert(changelog);

        // 2. 同步向量化入库，让 changelog 在对话中可检索
        try {
            String content = "【" + changelog.getType() + "】" + changelog.getTitle();
            if (changelog.getDescription() != null && !changelog.getDescription().isBlank()) {
                content += "\n" + changelog.getDescription();
            }
            if (changelog.getCommitHash() != null && !changelog.getCommitHash().isBlank()) {
                content += "\n提交: " + changelog.getCommitHash();
            }

            KbPersonalDoc doc = new KbPersonalDoc();
            doc.setUserId(1L);
            doc.setTitle("改动: " + changelog.getTitle());
            doc.setContentMd(content);
            doc.setSummary(content.length() > 100 ? content.substring(0, 100) + "..." : content);
            doc.setStatus("PUBLISHED");
            doc.setCreatedAt(LocalDateTime.now());
            doc.setUpdatedAt(LocalDateTime.now());
            personalDocMapper.insert(doc);

            float[] vector = embeddingService.embed(content);
            embeddingService.insertVector(vector, doc.getId());
            log.info("Changelog vectorized and stored as doc #{}: {}", doc.getId(), changelog.getTitle());
        } catch (Exception e) {
            log.warn("Failed to vectorize changelog: {}", e.getMessage());
        }

        return Result.ok(changelog);
    }

    @DeleteMapping("/{id}")
    public Result<?> delete(@PathVariable Long id) {
        changelogMapper.deleteById(id);
        return Result.ok();
    }
}
