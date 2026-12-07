package com.oh.knowledgehub.controller;

import com.oh.knowledgehub.common.Result;
import com.oh.knowledgehub.entity.KbPersonalDoc;
import com.oh.knowledgehub.service.PoolService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/pool")
@RequiredArgsConstructor
public class PoolController {

    private final PoolService poolService;

    /** 列出自由区文件 */
    @GetMapping("/list")
    public Result<List<PoolService.PoolFile>> list() {
        return Result.ok(poolService.listFiles());
    }

    /** 读取文件内容 */
    @GetMapping("/file")
    public Result<Map<String, Object>> readFile(@RequestParam("path") String path) {
        String content = poolService.readFile(path);
        if (content == null) return Result.fail("文件不存在");
        return Result.ok(Map.of("path", path, "content", content));
    }

    /** 保存文件 */
    @PutMapping("/file")
    public Result<Void> saveFile(@RequestParam("path") String path, @RequestBody Map<String, String> body) {
        poolService.saveFile(path, body.getOrDefault("content", ""));
        return Result.ok();
    }

    /** 搜索自由区文件 */
    @GetMapping("/search")
    public Result<List<PoolService.PoolFile>> search(@RequestParam("q") String q) {
        return Result.ok(poolService.search(q));
    }

    /** 导入成品库 */
    @PostMapping("/import")
    public Result<KbPersonalDoc> importToKb(@RequestBody Map<String, String> body) {
        String path = body.get("path");
        String category = body.get("category");
        String title = body.get("title");
        if (path == null || path.isBlank()) return Result.fail("文件路径不能为空");
        KbPersonalDoc doc = poolService.importToKb(path, category, title);
        return Result.ok(doc);
    }
}
