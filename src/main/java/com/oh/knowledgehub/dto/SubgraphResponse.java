package com.oh.knowledgehub.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 局部子图响应 DTO
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SubgraphResponse {
    private Long centerId;
    private List<GraphNode> nodes;
    private List<GraphEdge> edges;
}
