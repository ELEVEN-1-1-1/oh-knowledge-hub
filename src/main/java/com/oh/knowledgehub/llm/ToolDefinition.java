package com.oh.knowledgehub.llm;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 工具定义 — 描述一个 LLM 可调用的系统能力。
 *
 * @param name        工具名，LLM 通过此名称调用
 * @param description 一句话描述，帮助 LLM 判断何时使用
 * @param parameters  JSON Schema 格式的参数定义
 */
public record ToolDefinition(
        String name,
        String description,
        JsonNode parameters) {
}
