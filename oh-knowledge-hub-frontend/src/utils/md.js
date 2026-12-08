import MarkdownIt from 'markdown-it'

/**
 * Markdown 渲染器 — 全局注入自定义 className
 *
 * 管线：LLM Markdown → markdownIt.parse() → AST tokens
 *                                    ↓
 *                           注入 md-* className
 *                                    ↓
 *                           HTML + 自定义类名
 *                                    ↓
 *                           CSS .md-* 选择器美化
 */

const md = new MarkdownIt({
  html: false,
  breaks: true,
  linkify: true
})

// ===================== 工具函数 =====================

/** 给块级元素加类名 */
function wrapBlock(tag, cls, content) {
  return `<${tag} class="${cls}">${content}</${tag}>`
}

/** 标题 → 锚点 slug（中文保留，空白转 -，去掉特殊字符） */
export function slugify(text) {
  return (text || '').trim().replace(/\s+/g, '-').replace(/[^\w\u4e00-\u9fa5-]/g, '')
}

/** 从 inline token children 提取纯文本（跳过格式 token，保留 text/code_inline） */
function inlinePlainText(inlineToken) {
  if (!inlineToken || !inlineToken.children) return ''
  return inlineToken.children
    .filter(c => c.type === 'text' || c.type === 'code_inline')
    .map(c => c.content)
    .join('')
}

/**
 * 从 Markdown 提取指定级别标题列表（单一 slug 来源）。
 * 与 heading_open 渲染规则共用 inlinePlainText + slugify，保证锚点 id 与 TOC 一致。
 * @returns [{ title, slug }]
 */
export function extractHeadings(contentMd, tag = 'h2') {
  const tokens = md.parse(contentMd || '', {})
  const items = []
  for (let i = 0; i < tokens.length; i++) {
    const t = tokens[i]
    if (t.type === 'heading_open' && t.tag === tag) {
      const title = inlinePlainText(tokens[i + 1]).trim()
      if (!title) continue
      items.push({ title, slug: slugify(title) })
    }
  }
  return items
}

// ===================== 自定义渲染规则 =====================

// 标题（注入锚点 id，供 TOC 跳转）
md.renderer.rules.heading_open = function (t, idx) {
  const level = t[idx].tag                           // h1 / h2 / h3 / h4 / h5 / h6
  const text = inlinePlainText(t[idx + 1])           // 下一个 inline token 提取纯文本
  const slug = slugify(text)
  return `<${level} class="md-heading md-${level}"${slug ? ` id="toc-${slug}"` : ''}>`
}
md.renderer.rules.heading_close = (t, idx) => `</${t[idx].tag}>`

// 段落
md.renderer.rules.paragraph_open = () => '<p class="md-p">'
md.renderer.rules.paragraph_close = () => '</p>'

// 列表
md.renderer.rules.bullet_list_open = () => '<ul class="md-ul">'
md.renderer.rules.bullet_list_close = () => '</ul>'
md.renderer.rules.ordered_list_open = () => '<ol class="md-ol">'
md.renderer.rules.ordered_list_close = () => '</ol>'
md.renderer.rules.list_item_open = () => '<li class="md-li">'
md.renderer.rules.list_item_close = () => '</li>'

// 代码
md.renderer.rules.code_inline = (t, idx) => `<code class="md-code">${md.utils.escapeHtml(t[idx].content)}</code>`
md.renderer.rules.fence = (t, idx) => {
  const info = t[idx].info ? md.utils.escapeHtml(t[idx].info.split(/\s+/)[0]) : ''
  const code = md.utils.escapeHtml(t[idx].content)
  const langTag = info && info !== 'text' && info !== 'plain'
    ? `<span class="md-lang-tag">${info}</span>`
    : ''
  return `<pre class="md-pre"><code class="md-fence">${langTag}${code}</code></pre>`
}
md.renderer.rules.code_block = (t, idx) => {
  return `<pre class="md-pre"><code class="md-codeblock">${md.utils.escapeHtml(t[idx].content)}</code></pre>`
}

// 行内样式
md.renderer.rules.strong_open = () => '<strong class="md-strong">'
md.renderer.rules.strong_close = () => '</strong>'
md.renderer.rules.em_open = () => '<em class="md-em">'
md.renderer.rules.em_close = () => '</em>'
md.renderer.rules.s = (t, idx) => `<s class="md-s">${t[idx].content}</s>`

// 链接 + 安全过滤
const defaultLinkOpen = md.renderer.rules.link_open
md.renderer.rules.link_open = function (tokens, idx, opts, env, self) {
  const href = tokens[idx].attrGet('href')
  if (href) {
    const lower = href.trim().toLowerCase()
    if (lower.startsWith('javascript:') || lower.startsWith('data:') || lower.startsWith('vbscript:')) {
      tokens[idx].attrSet('href', '#')
      tokens[idx].attrSet('title', '危险链接已移除: ' + href)
    }
  }
  tokens[idx].attrJoin('class', 'md-link')
  return self.renderToken(tokens, idx, opts)
}
md.renderer.rules.link_close = () => '</a>'

// 图片
md.renderer.rules.image = (t, idx) => {
  const src = md.utils.escapeHtml(t[idx].attrGet('src') || '')
  const alt = md.utils.escapeHtml(t[idx].content || '')
  return `<img class="md-img" src="${src}" alt="${alt}" loading="lazy" />`
}

// 引用
md.renderer.rules.blockquote_open = () => '<blockquote class="md-blockquote">'
md.renderer.rules.blockquote_close = () => '</blockquote>'

// 水平线
md.renderer.rules.hr = () => '<hr class="md-hr" />'

// 表格
md.renderer.rules.table_open = () => '<table class="md-table">'
md.renderer.rules.table_close = () => '</table>'
md.renderer.rules.thead_open = () => '<thead class="md-thead">'
md.renderer.rules.thead_close = () => '</thead>'
md.renderer.rules.tbody_open = () => '<tbody class="md-tbody">'
md.renderer.rules.tbody_close = () => '</tbody>'
md.renderer.rules.tr_open = () => '<tr class="md-tr">'
md.renderer.rules.tr_close = () => '</tr>'
md.renderer.rules.th_open = () => '<th class="md-th">'
md.renderer.rules.th_close = () => '</th>'
md.renderer.rules.td_open = () => '<td class="md-td">'
md.renderer.rules.td_close = () => '</td>'

// 硬换行
md.renderer.rules.hardbreak = () => '<br class="md-br" />'
md.renderer.rules.softbreak = () => '<br class="md-br" />'

export { md }
export default md
