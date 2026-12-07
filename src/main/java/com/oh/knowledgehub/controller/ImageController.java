package com.oh.knowledgehub.controller;

import com.oh.knowledgehub.common.Result;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;
import java.util.UUID;
import jakarta.annotation.PostConstruct;

@Slf4j
@RestController
@RequestMapping("/images")
public class ImageController {

    private static final String IMAGE_DIR = "data/images";

    @PostConstruct
    void init() {
        log.info("ImageController loaded, image dir: {}", Paths.get(IMAGE_DIR).toAbsolutePath());
    }

    @PostMapping("/upload")
    public Result<?> upload(@RequestParam("file") MultipartFile file) {
        log.info(">>> Image upload called, file={}, size={}", file.getOriginalFilename(), file.getSize());
        try {
            String originalName = file.getOriginalFilename();
            String ext = ".png";
            if (originalName != null && originalName.contains(".")) {
                ext = originalName.substring(originalName.lastIndexOf("."));
            }
            String filename = UUID.randomUUID().toString() + ext;
            Path dir = Paths.get(System.getProperty("user.dir"), IMAGE_DIR);
            Files.createDirectories(dir);
            Path target = dir.resolve(filename);
            Files.copy(file.getInputStream(), target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);

            String url = "/api/v1/images/" + filename;
            log.info("Image uploaded: {}", url);
            return Result.ok(Map.of("url", url));
        } catch (IOException e) {
            log.error("Image upload failed", e);
            return Result.fail(500, "上传失败: " + e.getMessage());
        }
    }

    @GetMapping("/{filename}")
    public void serve(@PathVariable String filename, HttpServletResponse resp) {
        try {
            Path path = Paths.get(IMAGE_DIR, filename);
            if (!Files.exists(path)) {
                resp.setStatus(404);
                return;
            }
            String contentType = Files.probeContentType(path);
            resp.setContentType(contentType != null ? contentType : "image/png");
            Files.copy(path, resp.getOutputStream());
        } catch (IOException e) {
            resp.setStatus(500);
        }
    }
}
