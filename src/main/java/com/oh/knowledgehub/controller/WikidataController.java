package com.oh.knowledgehub.controller;

import com.oh.knowledgehub.common.Result;
import com.oh.knowledgehub.service.WikidataService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/wikidata")
@RequiredArgsConstructor
public class WikidataController {

    private final WikidataService wikidataService;

    /** 搜索 Wikidata 实体 */
    @GetMapping("/search")
    public Result<List<WikidataService.WikidataEntity>> search(@RequestParam("q") String q) {
        return Result.ok(wikidataService.searchEntities(q));
    }

    /** 获取实体关联 */
    @GetMapping("/entity/{qid}")
    public Result<Map<String, Object>> getEntity(@PathVariable String qid) {
        return Result.ok(wikidataService.getEntityRelations(qid));
    }

    /** 快速获取文档的外部知识增强（根据标题搜索 + 返回关联） */
    @GetMapping("/enhance")
    public Result<Map<String, Object>> enhance(@RequestParam("title") String title) {
        var entities = wikidataService.searchEntities(title);
        if (entities.isEmpty()) return Result.fail("未找到匹配的 Wikidata 实体");

        var topEntity = entities.get(0);
        var relations = wikidataService.getEntityRelations(topEntity.qid());
        relations.put("searchResults", entities);
        return Result.ok(relations);
    }
}
