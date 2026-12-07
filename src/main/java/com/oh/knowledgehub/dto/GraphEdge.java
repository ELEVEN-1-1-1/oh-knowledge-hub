package com.oh.knowledgehub.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 图可视化边 DTO
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GraphEdge {
    private Long source;         // srcDocId
    private Long target;         // dstDocId
    private String relation;     // references / contradicts / supersedes / part_of / related_to
    private Double weight;       // 0.0 ~ 1.0
    private String sourceType;   // wikilink / manual / auto_detect
}
