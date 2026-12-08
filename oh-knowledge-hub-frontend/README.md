# 伴生式知识中枢 — 前端 (Vue 3)

## 快速启动

```bash
npm install
npm run dev
```

前端运行在 `http://localhost:5173`，API 请求自动代理到后端 `http://localhost:8080`。

请确保后端 Spring Boot 已启动（`oh-knowledge-hub/mvn spring-boot:run`）。

## 页面

| 路由 | 页面 | 说明 |
|------|------|------|
| /ai/chat | 对话工作台 | SSE 流式聊天 + 会话管理 |
| /ai/curate | 整编工作台 | 候选区 + 审核队列 |
| /kb/personal | 个人知识库 | 笔记浏览/搜索/新建 + 灵感墙 |
| /kb/personal/:id | 笔记详情 | Markdown 渲染 + 导出 |
| /kb/org | 小组知识库 | 已审核文档 + 管理员审核 |
| /kb/projects/:id/apidoc | 项目 API 文档 | 五章节展开 |
| /kb/workspaces | 工作区管理 | 创建/编辑/建桥 |

## 技术栈

- Vue 3 + Composition API
- Vite 5
- Pinia 状态管理
- Vue Router 4
- Ant Design Vue 4
- AntV G6 5（知识图谱预留）
- Markdown-it（渲染）
- Axios + SSE（API 通信）
