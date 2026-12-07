package com.oh.knowledgehub.controller;

import com.oh.knowledgehub.common.Result;
import com.oh.knowledgehub.entity.KbOrgDoc;
import com.oh.knowledgehub.mapper.KbOrgDocMapper;
import com.oh.knowledgehub.workspace.KbRetrievalGateway;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import org.springframework.security.core.context.SecurityContextHolder;

@RestController
@RequestMapping("/kb")
@RequiredArgsConstructor
@Tag(name = "小组知识库", description = "小组共享文档浏览")
public class OrgKbController {

    private final KbOrgDocMapper orgDocMapper;
    private final KbRetrievalGateway retrievalGateway;

    @Operation(summary = "浏览小组已审核文档")
    @GetMapping("/org/docs")
    public Result<List<KbOrgDoc>> listDocs() {
        Long userId = getCurrentUserId();
        return Result.ok(retrievalGateway.listOrgDocs(userId));
    }

    @Operation(summary = "获取小组库文档详情")
    @GetMapping("/org/docs/{id}")
    public Result<KbOrgDoc> getDoc(@PathVariable Long id) {
        return Result.ok(orgDocMapper.selectById(id));
    }

    private Long getCurrentUserId() {
        Object principal = SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        return principal instanceof Long ? (Long) principal : 1L;
    }
}
