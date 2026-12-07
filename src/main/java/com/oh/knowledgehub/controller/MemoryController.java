package com.oh.knowledgehub.controller;

import com.oh.knowledgehub.common.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/memory")
@RequiredArgsConstructor
@Tag(name = "记忆管理", description = "读写记忆文件")
public class MemoryController {

    private static final Path MEM_DIR = Path.of("data/memory/1_1");

    @Operation(summary = "读取记忆文件")
    @GetMapping("/{type}")
    public Result<?> read(@PathVariable String type) {
        Path file = MEM_DIR.resolve(type + ".md");
        if (!Files.exists(file)) {
            try {
                Files.createDirectories(MEM_DIR);
                Files.writeString(file, "（暂无）", StandardCharsets.UTF_8);
            } catch (IOException e) {
                return Result.fail("无法创建记忆文件");
            }
        }
        try {
            String content = Files.readString(file, StandardCharsets.UTF_8);
            return Result.ok(Map.of("type", type, "content", content));
        } catch (IOException e) {
            return Result.fail("读取失败: " + e.getMessage());
        }
    }

    @Operation(summary = "更新记忆文件")
    @PutMapping("/{type}")
    public Result<?> update(@PathVariable String type, @RequestBody Map<String, String> body) {
        String content = body.get("content");
        if (content == null) return Result.badRequest("内容不能为空");
        Path file = MEM_DIR.resolve(type + ".md");
        try {
            Files.createDirectories(MEM_DIR);
            Files.writeString(file, content, StandardCharsets.UTF_8);
            log.info("[Memory] Updated: {}", type);
            return Result.ok(Map.of("type", type, "saved", true));
        } catch (IOException e) {
            return Result.fail("写入失败: " + e.getMessage());
        }
    }
}
