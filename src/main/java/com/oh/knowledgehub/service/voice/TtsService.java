package com.oh.knowledgehub.service.voice;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.nio.file.*;
import java.util.Map;
import java.util.UUID;

/**
 * 文字转语音服务 — 调本地 GPT-SoVITS API。
 */
@Slf4j
@Service
public class TtsService {

    private static final String TTS_API = "http://localhost:9880/tts";
    private static final String REF_AUDIO = "D:/GPT-SoVITS/GPT-SoVITS/GPT-SoVITS-v3lora-20250228/output/slicer_opt/vocal_share_47640a6aef8f502d172a58a04347f4c3.mp4.reformatted.wav_10.wav_0000000000_0000212480.wav";
    private static final String AUDIO_DIR = "data/voice";
    private final RestTemplate restTemplate = new RestTemplate();

    /**
     * 合成语音，返回音频文件的可访问 URL。
     */
    public String synthesize(String text) {
        if (text == null || text.isBlank()) return null;

        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);

            Map<String, Object> body = new java.util.LinkedHashMap<>();
            body.put("text", text);
            body.put("text_lang", "zh");
            body.put("ref_audio_path", REF_AUDIO);
            body.put("prompt_lang", "zh");

            ResponseEntity<byte[]> resp = restTemplate.exchange(
                    TTS_API, HttpMethod.POST,
                    new HttpEntity<>(body, headers), byte[].class);

            if (!resp.getStatusCode().is2xxSuccessful() || resp.getBody() == null) {
                log.warn("[TTS] API 返回非 2xx: {}", resp.getStatusCode());
                return null;
            }

            // 保存音频文件
            Files.createDirectories(Path.of(AUDIO_DIR));
            String filename = UUID.randomUUID().toString().substring(0, 8) + ".wav";
            Path filePath = Path.of(AUDIO_DIR, filename);
            Files.write(filePath, resp.getBody());

            log.info("[TTS] 语音合成完成: {} bytes, text 长度={}", resp.getBody().length, text.length());
            return "/api/v1/voice/audio/" + filename;

        } catch (Exception e) {
            log.error("[TTS] 合成失败: {}", e.getMessage());
            return null;
        }
    }
}
