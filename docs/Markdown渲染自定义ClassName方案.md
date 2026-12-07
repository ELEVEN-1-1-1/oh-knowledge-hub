# Markdown 渲染管线：自定义 className 注入方案

## 管线概述

```
LLM 输出 Markdown
      ↓
markdown-it 解析为 AST (token 流)
      ↓
注入 md-* 自定义 className
      ↓
HTML + 自定义类名 (.md-h2, .md-p, .md-code...)
      ↓
CSS .md-* 选择器美化渲染
```

---

## 为什么需要这个方案

### 问题的本质

AI 对话输出的是 Markdown，最终渲染在页面上的是 HTML。中间需要的不仅仅是将 Markdown 转换成 HTML，还需要让这段 HTML **仅受当前组件控制**，不跟系统全局样式产生冲突。

如果不做 className 隔离，渲染结果是这样的：

```html
<!-- 默认输出：纯标签，没有类名 -->
<h2>Spring 配置</h2>
<p>核心注解包括 <code>@Autowired</code></p>
```

CSS 只能：

```css
/* 用标签选择器，但 h2/code 可能被全局样式覆盖 */
.ai-content h2 { ... }
.ai-content code { ... }
```

这种做法意味着：所有样式都依附于 HTML 标签本身。一旦同一个组件内出现系统级的 `<h2>` 或 `<code>`，或者多个页面用同一种标签但想要不同样式，就会产生冲突。

---

## 收益一：样式隔离，互不污染

注入 className 后：

```html
<h2 class="md-h2">Spring 配置</h2>
<p class="md-p">核心注解包括 <code class="md-code">@Autowired</code></p>
```

CSS 变成：

```css
/* 精确匹配组件内的元素，不波及外部 */
.ai-content .md-h2 { font-size: 18px; font-weight: 600; }
.ai-content .md-code { background: #f0ece4; font-family: monospace; }
```

`.md-h2` 只命中 markdown 渲染的 h2，系统其他地方的 h2 不受影响。两个页面可以各自定义 `.md-h2` 的样式而不冲突。`.md-pre` 和 `.md-table` 同理——聊天面板和知识库阅读页对代码块和表格的视觉要求不同，各自独立控制。

---

## 收益二：精确控制，不再绕弯路

标签选择器只能按标签名一刀切。 className 方案可以精确到特定元素：

**标签选择器做不到的区分：**

```css
/* 选中所有 pre，无法区分 "对话里的 pre" 和 "知识库里的 pre" */
pre { background: #f8f6f1; }
```

**className 方案可以：**

```css
/* 对话面板里的代码块 */
.chat-panel .md-pre { background: #f8f6f1; font-size: 13px; }

/* 知识库阅读页里的代码块 */
.doc-view .md-pre { background: #1e293b; color: #e2e8f0; font-size: 14px; }
```

同一个 `.md-pre` 在不同容器里有不同外观，不需要 `!important`，不需要嵌套层级，不需要覆盖写。

---

## 收益三：可扩展，新元素不影响旧样式

标签选择器的脆弱性在引入新元素时暴露：

```css
/* 今天加了一个表格渲染，需要手动写 table 样式 */
.ai-content table { ... }

/* 明天又要给这个表格加斑马纹 */
.ai-content tr:nth-child(even) { ... }
```

每次新增元素都要重写标签选择器，且可能影响未预期的范围。

className 方案中，新元素自带隔离：

```css
/* 表格样式写在一个独立位置，不影响其他元素 */
.md-table { width: 100%; border-collapse: collapse; }
.md-th { background: #f8f6f1; font-weight: 600; }
.md-td { padding: 8px 12px; border: 1px solid #e8e4dc; }
```

新增删除线、下划线、表情符号等渲染时，各自都有独立的 `.md-s`、`.md-em`、`.md-img` 类名。旧样式不需要调整。

---

## 收益四：调试直观，一眼看清来源

浏览器开发者工具打开渲染后的 HTML：

**无 className 时：**

```html
<div class="ai-content">
  <h2>Spring 配置</h2>
  <p>核心注解包括 <code>@Autowired</code></p>
</div>
```

你看不出这个 `<h2>` 是 markdown 渲染来的还是硬编码在模板里的。你需要选中元素 → 看 CSS 选择器的来源 → 反向推理才知道是哪个组件生成的。

**有 className 时：**

```html
<div class="ai-content">
  <h2 class="md-h2">Spring 配置</h2>
  <p class="md-p">核心注解包括 <code class="md-code">@Autowired</code></p>
</div>
```

`md-` 前缀就是它的身份声明——来自 markdown 渲染管线。不需要点开开发者工具检查来源就能判断。

---

## 收益五：可编程 hooks

标签选择器无法通过 JavaScript 操作。className 方案可以在运行时精准操作特定元素：

```javascript
// 给所有代码块添加复制按钮
document.querySelectorAll('.md-pre').forEach(el => {
  addCopyButton(el)
})

// 给所有表格添加排序功能
document.querySelectorAll('.md-table').forEach(el => {
  makeSortable(el)
})

// 给所有引用块添加折叠展开
document.querySelectorAll('.md-blockquote').forEach(el => {
  makeCollapsible(el)
})
```

如果要实现「点击代码块右上角复制代码」「引用块可以折叠」「表格支持排序」这些效果， className 方案不需要在 HTML 结构上做额外处理，直接用类名定位就行。

---

## 对比一览

| 维度 | 标签选择器方案 | className 方案 |
|---|---|---|
| 样式隔离 | 只能靠父容器 `.ai-content` 兜底 | 每个元素自带 `.md-*` 类名，完全隔离 |
| 跨页面复用 | 同一标签没法在不同容器里用不同样式 | `.md-*` 可在不同容器里有不同定义 |
| 扩展成本 | 新增元素需排查是否被其他选择器命中 | 新增元素自带类名，不影响已有逻辑 |
| 调试效率 | 查元素 → 看来源 → 推断归属 | 看类名就知道是 markdown 产物 |
| JS 操作 | `querySelector('pre')` 可能选到非渲染的 pre | `querySelector('.md-pre')` 精确命中 |
| 页面隔离 | 对话面板和知识库阅读页共享同一套标签样式 | 各自可以定义 `.md-*` |
