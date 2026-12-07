package com.oh.knowledgehub.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.oh.knowledgehub.common.Result;
import com.oh.knowledgehub.entity.KbPersonalDoc;
import com.oh.knowledgehub.mapper.KbPersonalDocMapper;
import com.oh.knowledgehub.service.graph.GraphLinker;
import com.oh.knowledgehub.service.EmbeddingService;
import com.oh.knowledgehub.service.MarkdownVault;
import com.oh.knowledgehub.workspace.KbRetrievalGateway;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.security.core.context.SecurityContextHolder;

@RestController
@RequestMapping("/kb/personal")
@RequiredArgsConstructor
@Tag(name = "Personal KB", description = "Personal notes CRUD, search, export, md-import")
public class PersonalKbController {

    private static final Pattern FM_PATTERN = Pattern.compile("^---\\s*\\n(.*?)\\n---\\s*\\n", Pattern.DOTALL);

    private final KbPersonalDocMapper personalDocMapper;
    private final KbRetrievalGateway retrievalGateway;
    private final EmbeddingService embeddingService;
    private final MarkdownVault markdownVault;
    private final GraphLinker graphLinker;

    @Operation(summary = "List personal docs")
    @GetMapping("/docs")
    public Result<List<KbPersonalDoc>> listDocs(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String category,
            @RequestParam(required = false, defaultValue = "updatedAt") String sortBy,
            @RequestParam(required = false, defaultValue = "desc") String sortDir) {
        Long userId = getCurrentUserId();
        if (q != null && !q.isBlank()) {
            return Result.ok(retrievalGateway.searchPersonalDocs(userId, q));
        }
        return Result.ok(retrievalGateway.listPersonalDocs(userId, category, sortBy, sortDir));
    }

    @Operation(summary = "List personal categories")
    @GetMapping("/categories")
    public Result<List<Map<String, Object>>> listCategories() {
        Long userId = getCurrentUserId();
        return Result.ok(retrievalGateway.listPersonalCategories(userId));
    }

    @Operation(summary = "相似卡片推荐 — 基于语义向量搜索")
    @GetMapping("/docs/{id}/similar")
    public Result<List<Map<String, Object>>> similarDocs(@PathVariable Long id,
                                                          @RequestParam(defaultValue = "6") int topK) {
        Long userId = getCurrentUserId();

        KbPersonalDoc doc = personalDocMapper.selectById(id);
        if (doc == null || doc.getContentMd() == null || doc.getContentMd().isBlank()) {
            return Result.ok(List.of());
        }

        float[] vector = embeddingService.embed(doc.getContentMd());
        var hits = embeddingService.searchSimilar(vector, topK + 1);

        List<Long> similarIds = new ArrayList<>();
        List<Float> scores = new ArrayList<>();
        for (int i = 0; i < hits.docIds().length; i++) {
            if (hits.docIds()[i] == id) continue;
            similarIds.add(hits.docIds()[i]);
            scores.add(hits.scores()[i]);
            if (similarIds.size() >= topK) break;
        }

        if (similarIds.isEmpty()) return Result.ok(List.of());

        Map<Long, KbPersonalDoc> docMap = personalDocMapper.selectBatchIds(similarIds)
                .stream().collect(Collectors.toMap(KbPersonalDoc::getId, d -> d));

        List<Map<String, Object>> result = new ArrayList<>();
        for (int i = 0; i < similarIds.size(); i++) {
            KbPersonalDoc similar = docMap.get(similarIds.get(i));
            if (similar == null) continue;
            result.add(Map.of(
                    "id", similar.getId(),
                    "title", similar.getTitle(),
                    "summary", similar.getSummary() != null ? similar.getSummary()
                            : (similar.getContentMd() != null ? similar.getContentMd().substring(0, Math.min(120, similar.getContentMd().length())) : ""),
                    "similarity", scores.get(i)
            ));
        }

        return Result.ok(result);
    }

    @Operation(summary = "Create personal doc")
    @PostMapping("/docs")
    public Result<KbPersonalDoc> createDoc(@RequestBody KbPersonalDoc doc) {
        Long userId = getCurrentUserId();
        doc.setUserId(userId);
        doc.setStatus("PUBLISHED");
        personalDocMapper.insert(doc);

        graphLinker.linkOnSave(doc);

        float[] vector = embeddingService.embed(doc.getContentMd());
        embeddingService.insertVector(vector, doc.getId());
        doc.setVectorId("faiss-" + doc.getId());

        String path = String.format("personal/%d/docs/%d.md", userId, doc.getId());
        markdownVault.mirrorToMinio(path, doc.getContentMd());
        doc.setMinioPath(path);
        personalDocMapper.updateById(doc);

        return Result.ok(doc);
    }

    @Operation(summary = "Import Markdown file with front-matter")
    @PostMapping("/import-md")
    public Result<KbPersonalDoc> importMd(@RequestParam("file") MultipartFile file) {
        Long userId = getCurrentUserId();

        StringBuilder raw = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                raw.append(line).append("\n");
            }
        } catch (Exception e) {
            return Result.fail(500, "Failed to read file: " + e.getMessage());
        }

        String content = raw.toString();

        String title = null;
        String tags = null;
        String category = null;
        String summary = null;
        int bodyStart = 0;

        Matcher fmMatcher = FM_PATTERN.matcher(content);
        if (fmMatcher.find()) {
            String fm = fmMatcher.group(1);
            bodyStart = fmMatcher.end();
            for (String fmLine : fm.split("\n")) {
                if (fmLine.startsWith("title:")) {
                    title = fmLine.substring("title:".length()).trim();
                    title = stripQuotes(title);
                } else if (fmLine.startsWith("tags:")) {
                    tags = fmLine.substring("tags:".length()).trim();
                    tags = stripQuotes(tags);
                } else if (fmLine.startsWith("category:")) {
                    category = fmLine.substring("category:".length()).trim();
                    category = stripQuotes(category);
                } else if (fmLine.startsWith("summary:")) {
                    summary = fmLine.substring("summary:".length()).trim();
                    summary = stripQuotes(summary);
                }
            }
        }

        if (title == null || title.isBlank()) {
            String fn = file.getOriginalFilename();
            if (fn != null && fn.toLowerCase().endsWith(".md")) {
                title = fn.substring(0, fn.length() - 3);
            } else {
                title = fn != null ? fn : "\u672a\u547d\u540d\u6587\u6863";
            }
        }

        String body = content.substring(bodyStart).trim();
        if (summary == null || summary.isBlank()) {
            summary = body.length() > 200 ? body.substring(0, 200) : body;
        }

        KbPersonalDoc doc = new KbPersonalDoc();
        doc.setUserId(userId);
        doc.setTitle(title);
        doc.setTags(tags);
        doc.setCategory(category);
        doc.setSummary(summary);
        doc.setContentMd(body);
        doc.setStatus("PUBLISHED");
        personalDocMapper.insert(doc);
        graphLinker.linkOnSave(doc);
        float[] vector = embeddingService.embed(doc.getContentMd());
        embeddingService.insertVector(vector, doc.getId());
        doc.setVectorId("faiss-" + doc.getId());
        String mp = String.format("personal/%d/docs/%d.md", userId, doc.getId());
        markdownVault.mirrorToMinio(mp, doc.getContentMd());
        doc.setMinioPath(mp);
        personalDocMapper.updateById(doc);
        return Result.ok(doc);
    }

    private String stripQuotes(String s) {
        if (s == null) return null;
        s = s.trim();
        if ((s.startsWith("\"") && s.endsWith("\""))
                || (s.startsWith("'") && s.endsWith("'"))) {
            s = s.substring(1, s.length() - 1).trim();
        }
        return s;
    }

    @Operation(summary = "Get doc detail")
    @GetMapping("/docs/{id}")
    public Result<KbPersonalDoc> getDoc(@PathVariable Long id) {
        return Result.ok(personalDocMapper.selectById(id));
    }

    @Operation(summary = "Update doc")
    @PutMapping("/docs/{id}")
    public Result<?> updateDoc(@PathVariable Long id, @RequestBody KbPersonalDoc doc) {
        doc.setId(id);
        personalDocMapper.updateById(doc);
        return Result.ok();
    }

    @Operation(summary = "Delete doc")
    @DeleteMapping("/docs/{id}")
    public Result<?> deleteDoc(@PathVariable Long id) {
        personalDocMapper.deleteById(id);
        embeddingService.removeVector(id);
        return Result.ok();
    }

    @Operation(summary = "Export as Markdown file")
    @GetMapping("/docs/{id}/export.md")
    public ResponseEntity<byte[]> exportDoc(@PathVariable Long id) {
        KbPersonalDoc doc = personalDocMapper.selectById(id);
        if (doc == null) {
            return ResponseEntity.notFound().build();
        }
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType("text/markdown; charset=UTF-8"));
        headers.setContentDisposition(ContentDisposition.builder("attachment")
                .filename(doc.getTitle() + ".md", StandardCharsets.UTF_8).build());
        byte[] content = (doc.getContentMd() != null ? doc.getContentMd() : "")
                .getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok().headers(headers).body(content);
    }

    private Long getCurrentUserId() {
        Object principal = SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        return principal instanceof Long ? (Long) principal : 1L;
    }

}