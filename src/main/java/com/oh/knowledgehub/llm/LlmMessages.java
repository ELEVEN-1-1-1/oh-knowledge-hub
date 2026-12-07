package com.oh.knowledgehub.llm;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Claude Messages API 请求/响应 DTO
 * 数据格式转换处理
 */
public class LlmMessages {

    @Data @Builder @NoArgsConstructor @AllArgsConstructor
    public static class Request {
        private String model;
        @JsonProperty("max_tokens")
        private int maxTokens;
        private double temperature;
        private String system;
        private List<Message> messages;
        @JsonProperty("response_format")
        private ResponseFormat responseFormat;
    }

    @Data @Builder @NoArgsConstructor @AllArgsConstructor
    public static class Message {
        private String role; // user / assistant
        private String content;
    }

    @Data @Builder @NoArgsConstructor @AllArgsConstructor
    public static class ResponseFormat {
        private String type; // json_object / text
    }

    @Data @Builder @NoArgsConstructor @AllArgsConstructor
    public static class Response {
        private String id;
        private String model;
        private List<ContentBlock> content;
        private Usage usage;

        public String getTextContent() {
            if (content == null) return "";
            return content.stream()
                    .filter(c -> "text".equals(c.type))
                    .map(ContentBlock::getText)
                    .reduce("", String::concat);
        }

        public String getToolCallName() {
            if (content == null) return null;
            return content.stream()
                    .filter(c -> "tool_use".equals(c.type))
                    .map(ContentBlock::getName)
                    .findFirst().orElse(null);
        }
    }

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class ContentBlock {
        private String type;
        private String text;
        private String name;
        private Object input;
    }

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class Usage {
        @JsonProperty("input_tokens")
        private int inputTokens;
        @JsonProperty("output_tokens")
        private int outputTokens;
    }

    // --- Streaming types ---
    @Data @NoArgsConstructor @AllArgsConstructor
    public static class StreamEvent {
        private String type; // message_start / content_block_delta / message_delta / message_stop / ping
        private ContentBlockDelta delta;
        private Usage usage;

        @Data @NoArgsConstructor @AllArgsConstructor
        public static class ContentBlockDelta {
            private String type; // text_delta
            @JsonProperty("text_delta")
            private TextDelta textDelta;

            @Data @NoArgsConstructor @AllArgsConstructor
            public static class TextDelta {
                private String text;
            }
        }
    }
}
