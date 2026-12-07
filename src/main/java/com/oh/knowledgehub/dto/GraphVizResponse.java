package com.oh.knowledgehub.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 图可视化响应 DTO
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GraphVizResponse {
    private List<GraphNode> nodes;
    private List<GraphEdge> edges;
    private Long centerId;
}
