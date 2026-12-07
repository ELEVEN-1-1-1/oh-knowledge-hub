package com.oh.knowledgehub.service.voice;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.UUID;

/**
 * 语音转文字服务 — 调本地 faster-whisper Python 脚本。
 */
@Slf4j
@Service
public class WhisperService {

    private static final String PYTHON_PATH = "D:/GPT-SoVITS/GPT-SoVITS/GPT-SoVITS-v3lora-20250228/runtime/python.exe";
    private static final String FFMPEG_PATH = "D:/GPT-SoVITS/GPT-SoVITS/GPT-SoVITS-v3lora-20250228/ffmpeg.exe";
    private static final String SCRIPT_PATH = System.getenv("WHISPER_SCRIPT_PATH");
    private static final String AUDIO_DIR = "data/voice";

    public String transcribe(byte[] audioBytes) {
        Path webmFile = null;
        Path wavFile = null;
        try {
            Files.createDirectories(Path.of(AUDIO_DIR));
            String id = UUID.randomUUID().toString().substring(0, 8);

            // 1. 保存原始 webm
            webmFile = Path.of(AUDIO_DIR, id + ".webm");
            Files.write(webmFile, audioBytes);

            // 2. ffmpeg webm → wav (16kHz mono，whisper 要求)
            wavFile = Path.of(AUDIO_DIR, id + ".wav");
            ProcessBuilder ffmpegPb = new ProcessBuilder(
                    FFMPEG_PATH, "-y", "-i", webmFile.toAbsolutePath().toString(),
                    "-ar", "16000", "-ac", "1", wavFile.toAbsolutePath().toString());
            ffmpegPb.redirectErrorStream(true);
            Process ffmpegProc = ffmpegPb.start();
            int ffmpegExit = ffmpegProc.waitFor();
            long wavSize = Files.size(wavFile);
            log.info("[Whisper] ffmpeg exit={}, webm={} bytes, wav={} bytes", ffmpegExit, audioBytes.length, wavSize);

            // 3. 调 Python 脚本转文字
            ProcessBuilder pb = new ProcessBuilder(PYTHON_PATH, SCRIPT_PATH, wavFile.toAbsolutePath().toString());
            pb.environment().put("PYTHONIOENCODING", "utf-8");
            pb.redirectErrorStream(true);
            Process process = pb.start();

            // 读输出
            StringBuilder result = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    result.append(line);
                }
            }

            int exitCode = process.waitFor();
            if (exitCode != 0) {
                String stderr = result.toString();
                log.error("[Whisper] 转写失败 exit={}, stderr: {}", exitCode,
                        stderr.length() > 200 ? stderr.substring(0, 200) : stderr);
                return "";
            }

            String text = result.toString().trim();
            log.info("[Whisper] 转写完成: {} 字", text.length());
            return text;

        } catch (Exception e) {
            log.error("[Whisper] 转写失败: {}", e.getMessage());
            return "";
        } finally {
            try { Files.deleteIfExists(webmFile); } catch (IOException ignored) {}
            try { Files.deleteIfExists(wavFile); } catch (IOException ignored) {}
        }
    }
}
