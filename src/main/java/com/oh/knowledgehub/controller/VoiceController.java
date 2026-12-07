package com.oh.knowledgehub.controller;

import com.oh.knowledgehub.common.Result;
import com.oh.knowledgehub.service.voice.TtsService;
import com.oh.knowledgehub.service.voice.WhisperService;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Path;
import java.util.Map;

@RestController
@RequestMapping("/voice")
@RequiredArgsConstructor
public class VoiceController {

    private final WhisperService whisperService;
    private final TtsService ttsService;

    @Operation(summary = "语音转文字 — 上传音频返回文本")
    @PostMapping("/recognize")
    public Result<?> recognize(@RequestParam("file") MultipartFile file) {
        if (file.isEmpty()) return Result.badRequest("音频文件为空");
        try {
            String text = whisperService.transcribe(file.getBytes());
            if (text.isBlank()) return Result.fail("未识别到语音内容");
            return Result.ok(Map.of("text", text));
        } catch (Exception e) {
            return Result.fail("语音识别失败: " + e.getMessage());
        }
    }

    @Operation(summary = "文字转语音 — 调 GPT-SoVITS 合成音频")
    @PostMapping("/synthesize")
    public Result<?> synthesize(@RequestBody Map<String, String> body) {
        String text = body.get("text");
        if (text == null || text.isBlank()) return Result.badRequest("文本为空");
        String url = ttsService.synthesize(text);
        if (url == null) return Result.fail("语音合成失败");
        return Result.ok(Map.of("url", url));
    }

    @Operation(summary = "播放合成的语音文件")
    @GetMapping("/audio/{filename}")
    public ResponseEntity<FileSystemResource> getAudio(@PathVariable String filename) {
        Path path = Path.of("data/voice", filename);
        FileSystemResource resource = new FileSystemResource(path);
        if (!resource.exists()) return ResponseEntity.notFound().build();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("audio/wav"))
                .body(resource);
    }
}
