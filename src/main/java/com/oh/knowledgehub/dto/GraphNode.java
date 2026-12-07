package com.oh.knowledgehub.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 图可视化节点 DTO
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GraphNode {
    private Long id;
    private String title;
    private String status;       // PUBLISHED / DRAFT / DRAFT_LOW
    private String trustLevel;   // L1 / L3 / L4
    private String category;     // 个人知识 / 聊天提取 / 整编产物
    private String docType;      // personal / insight
    private int edgeCount;       // 关联数（影响节点大小）
}
