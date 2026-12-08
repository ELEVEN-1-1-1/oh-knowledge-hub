<template>
  <div class="doc-detail" v-if="doc" :class="{ 'reading-active': readingMode }">
    <!-- 阅读模式：三栏布局 -->
    <div v-if="readingMode" class="reading-layout">
      <!-- 左栏：章节树（含当前 ≥2 篇才显示） -->
      <aside v-if="chapterList.length >= 2" class="chapter-sidebar" :class="{ collapsed: sidebarCollapsed }">
        <div class="chapter-tree">
          <div class="chapter-tree-title">
            <span>📖 目录</span>
            <button class="chapter-collapse-btn" @click="sidebarCollapsed = !sidebarCollapsed">
              {{ sidebarCollapsed ? '›' : '‹' }}
            </button>
          </div>

          <!-- 多层目录：部分 → 章 → 节 -->
          <template v-if="chapterTree.length > 0">
            <div v-for="part in chapterTree" :key="part.path" class="tree-part">
              <div class="tree-part-title">{{ part.title }}</div>
              <div v-for="ch in part.children" :key="ch.path || ch.id" class="tree-chapter">
                <template v-if="ch.type === 'chapter'">
                  <div class="tree-chapter-title" @click="toggleChapter(ch.path)">
                    <span class="tree-arrow" :class="{ open: isChapterOpen(part, ch) }">▸</span>
                    {{ ch.title }}
                  </div>
                  <div class="tree-chapter-desc" v-if="ch.desc && isChapterOpen(part, ch)">{{ ch.desc }}</div>
                  <div class="tree-chapter-items" v-if="isChapterOpen(part, ch)">
                    <div
                      v-for="leaf in ch.children"
                      :key="leaf.id"
                      class="chapter-item"
                      :class="{ active: leaf.id === doc.id }"
                      @click="leaf.id !== doc.id && viewDoc(leaf.id)"
                    >{{ leaf.title }}</div>
                  </div>
                </template>
                <!-- 无章包裹的直接叶子（挂在部分下） -->
                <div
                  v-else
                  class="chapter-item"
                  :class="{ active: ch.id === doc.id }"
                  @click="ch.id !== doc.id && viewDoc(ch.id)"
                >{{ ch.title }}</div>
              </div>
            </div>
          </template>

          <!-- 无层级：平铺兜底 -->
          <template v-else>
            <div
              v-for="ch in chapterList"
              :key="ch.id"
              class="chapter-item"
              :class="{ active: ch.id === doc.id }"
              @click="ch.id !== doc.id && viewDoc(ch.id)"
            >{{ ch.title }}</div>
          </template>
        </div>
      </aside>

      <!-- 中央：阅读列 -->
      <main class="reading-main">
        <div class="reading-topbar">
          <a-button type="text" class="back-btn" @click="$router.back()">
            <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><line x1="19" y1="12" x2="5" y2="12"/><polyline points="12 19 5 12 12 5"/></svg>
            返回
          </a-button>
          <div class="reading-title">{{ doc.title }}</div>
          <div class="reading-actions">
            <span class="trust-badge badge-published" v-if="trustLevel === 'L1'">⭐ L1</span>
            <span class="trust-badge badge-draft" v-else-if="trustLevel === 'L3'">📝 L3</span>
            <span class="trust-badge badge-draft-low" v-else-if="trustLevel === 'L4'">⬇ L4</span>
            <a-button size="small" type="text" class="doc-action" @click="enterEdit">
              <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M11 4H4a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2v-7"/><path d="M18.5 2.5a2.121 2.121 0 0 1 3 3L12 15l-4 1 1-4 9.5-9.5z"/></svg>
              编辑
            </a-button>
            <a-button size="small" type="text" class="doc-action" @click="exportMd">
              <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"/><polyline points="7 10 12 15 17 10"/><line x1="12" y1="15" x2="12" y2="3"/></svg>
              导出
            </a-button>
          </div>
        </div>
        <div class="reading-meta">
          <span>{{ doc.category }}</span>
          <span>·</span>
          <span>{{ formatDate(doc.updatedAt) }}</span>
        </div>

        <!-- 个人数仓：评分面板（阅读模式） -->
        <div v-if="!editMode" class="reading-score-section">
          <ScorePanel :doc-id="doc.id" ref="scorePanel" @updated="onScoreUpdated" />
        </div>

        <!-- 编辑态：阅读模式下进入编辑表单 -->
        <div v-if="editMode" class="doc-edit">
          <div class="edit-field">
            <label class="edit-label">标题</label>
            <input v-model="editTitle" class="edit-input" />
          </div>
          <div class="edit-field">
            <label class="edit-label">分类</label>
            <input v-model="editCategory" class="edit-input" />
          </div>
          <div class="edit-field">
            <label class="edit-label">内容（Markdown）</label>
            <textarea v-model="editContent" class="edit-textarea" rows="16"></textarea>
          </div>
          <div class="edit-actions">
            <a-button @click="cancelEdit">取消</a-button>
            <a-button type="primary" :loading="saving" @click="saveEdit">保存</a-button>
          </div>
        </div>

        <!-- 阅读态 -->
        <template v-else>
          <div class="doc-content" v-html="renderMd(readingContent())"></div>

          <!-- 翻页导航 -->
          <div class="reading-pager" v-if="prevChapter || nextChapter">
            <a-button v-if="prevChapter" type="text" class="pager-btn" @click="viewDoc(prevChapter.id)">
              <span class="pager-arrow">←</span>
              <span class="pager-text">{{ prevChapter.title }}</span>
            </a-button>
            <span v-else class="pager-placeholder"></span>
            <a-button v-if="nextChapter" type="text" class="pager-btn next" @click="viewDoc(nextChapter.id)">
              <span class="pager-text">{{ nextChapter.title }}</span>
              <span class="pager-arrow">→</span>
            </a-button>
            <span v-else class="pager-placeholder"></span>
          </div>
        </template>
      </main>

      <!-- 右栏：TOC + Wiki 查询 -->
      <aside class="toc-sidebar">
        <div v-if="tocItems.length >= 3">
          <div class="toc-title">本页目录</div>
          <div
            v-for="item in tocItems"
            :key="item.slug"
            class="toc-item"
            :class="{ active: activeToc === item.slug }"
            @click="scrollToAnchor(item.slug)"
          >{{ item.title }}</div>
        </div>

        <!-- Wiki 术语查询 -->
        <div class="wiki-query">
          <div class="wiki-query-title">🔍 Wiki 查询</div>
          <div class="wiki-query-input">
            <input v-model="wikiQuery" placeholder="选中正文或输入术语..." @keyup.enter="searchWiki" />
            <button class="wiki-search-btn" @click="searchWiki">查</button>
          </div>

          <div v-if="loadingWiki" class="wiki-loading">查询中...</div>
          <div v-else-if="wikiError" class="wiki-error">{{ wikiError }}</div>

          <!-- 候选列表 -->
          <div v-else-if="wikiCandidates.length" class="wiki-candidates">
            <div
              v-for="c in wikiCandidates"
              :key="c.qid"
              class="wiki-candidate"
              @click="selectWikiEntity(c.qid)"
            >
              <div class="wiki-candidate-label">{{ c.label }} <span class="wiki-qid">{{ c.qid }}</span></div>
              <div class="wiki-candidate-desc" v-if="c.description">{{ c.description }}</div>
            </div>
          </div>

          <!-- 实体解释卡片 -->
          <div v-else-if="wikiEntity" class="wiki-entity-card">
            <div class="wiki-entity-label">{{ wikiEntity.label }}</div>
            <div class="wiki-entity-desc" v-if="wikiEntity.description">{{ wikiEntity.description }}</div>
            <div v-for="(items, relation) in wikiEntity.relations" :key="relation" class="wiki-rel-group">
              <div class="wiki-rel-label">{{ relation }}</div>
              <div class="wiki-rel-items">
                <a v-for="item in items" :key="item.qid" class="wiki-rel-item"
                  :href="'https://www.wikidata.org/wiki/' + item.qid" target="_blank">
                  {{ item.label }} <span class="wiki-qid">{{ item.qid }}</span>
                </a>
              </div>
            </div>
            <a class="wiki-wd-link" :href="'https://www.wikidata.org/wiki/' + wikiEntity.qid" target="_blank">
              在 Wikidata 中查看 →
            </a>
          </div>
        </div>
      </aside>
    </div>

    <!-- 普通模式：现有布局 -->
    <template v-else>
    <!-- 顶部 -->
    <div class="doc-topbar">
      <a-button type="text" @click="$router.back()" class="back-btn">
        <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><line x1="19" y1="12" x2="5" y2="12"/><polyline points="12 19 5 12 12 5"/></svg>
        返回
      </a-button>
      <div class="doc-topbar-right">
        <span class="trust-badge badge-published" v-if="trustLevel === 'L1'">⭐ L1 已验证</span>
        <span class="trust-badge badge-draft" v-else-if="trustLevel === 'L3'">📝 L3 草稿</span>
        <span class="trust-badge badge-draft-low" v-else-if="trustLevel === 'L4'">⬇ L4 低可信度</span>
        <a-button size="small" type="text" class="doc-action" @click="editMode ? cancelEdit() : enterEdit()">
          <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M11 4H4a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2v-7"/><path d="M18.5 2.5a2.121 2.121 0 0 1 3 3L12 15l-4 1 1-4 9.5-9.5z"/></svg>
          {{ editMode ? '取消编辑' : '编辑' }}
        </a-button>
        <a-button size="small" type="text" class="doc-action" @click="exportMd">
          <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"/><polyline points="7 10 12 15 17 10"/><line x1="12" y1="15" x2="12" y2="3"/></svg>
          导出
        </a-button>
      </div>
    </div>

    <!-- 标题区 -->
    <div class="doc-header">
      <h1 class="doc-title">{{ doc.title }}</h1>
      <div class="doc-meta">
        <div class="doc-meta-item">
          <span class="meta-label">来源</span>
          <span class="meta-value">对话会话 #{{ doc.sourceSessionId || '—' }}</span>
        </div>
        <div class="doc-meta-item">
          <span class="meta-label">整理时间</span>
          <span class="meta-value">{{ formatDate(doc.updatedAt) }}</span>
        </div>
        <div class="doc-meta-item" v-if="doc.category">
          <span class="meta-label">分类</span>
          <span class="meta-value">{{ doc.category }}</span>
        </div>
      </div>
      <div class="doc-tags" v-if="doc.tags">
        <span v-for="t in (typeof doc.tags === 'string' ? doc.tags.split(',').filter(Boolean) : [])" :key="t" class="doc-tag">{{ t.trim() }}</span>
      </div>
    </div>

    <!-- 个人数仓：评分面板 -->
    <div v-if="!editMode" class="doc-score-section">
      <ScorePanel :doc-id="doc.id" ref="scorePanel" @updated="onScoreUpdated" />
    </div>

   <!-- 正文/编辑 -->
   <div v-if="!editMode" class="doc-content" v-html="renderMd(doc.contentMd)"></div>
   <div v-else class="doc-edit">
     <div class="edit-field">
       <label class="edit-label">标题</label>
       <input v-model="editTitle" class="edit-input" />
     </div>
     <div class="edit-field">
       <label class="edit-label">分类</label>
       <select v-model="editCategory" class="edit-select" @change="onCategoryChange">
         <optgroup label="知识熔炉">
           <option value="Crucible/原矿">⛏️ 原矿（待加工）</option>
           <option value="Crucible/坯料">🧱 坯料（单卡片）</option>
           <option value="Crucible/成品">✨ 成品（MOC/长文）</option>
         </optgroup>
         <optgroup label="其他分类">
           <option v-if="!meditationHidden" value="Meditation">🌙 沉思录</option>
           <option v-for="o in otherCategories" :key="o.value" :value="o.value">{{ o.label }}</option>
         </optgroup>
       </select>
     </div>
     <!-- 升级检查清单 -->
     <div v-if="showPromotionCheck" class="promotion-check">
       <div class="check-title">{{ promotionTitle }}</div>
       <label v-for="(item, i) in promotionItems" :key="i" class="check-item">
         <input type="checkbox" v-model="item.checked" />
         <span>{{ item.text }}</span>
       </label>
       <div class="check-tip">{{ promotionTip }}</div>
     </div>
     <div class="edit-field">
       <label class="edit-label">内容（Markdown）</label>
       <textarea v-model="editContent" class="edit-textarea" rows="16"></textarea>
     </div>
     <div class="edit-actions">
       <a-button @click="cancelEdit">取消</a-button>
       <a-button type="primary" :loading="saving" @click="saveEdit">保存</a-button>
     </div>
   </div>

   <!-- 底部来源 -->
    <div class="doc-footer">
      <div class="footer-line"></div>
      <div class="footer-info">
        <span>来源: 对话会话 #{{ doc.sourceSessionId || '—' }}</span>
        <span>·</span>
        <span>{{ formatDate(doc.updatedAt) }}</span>
        <span>·</span>
        <span>整编自 AI 对话</span>
      </div>
    </div>
    </template>
  </div>
  <div v-else class="doc-loading">
    <a-spin />
  </div>
</template>

<script setup>
import { ref, computed, onMounted, onBeforeUnmount, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { getPersonalDoc, updatePersonalDoc, listPersonalDocs } from '../api/kb'
import { searchWikidata, getWikidataEntity } from '../api/wikidata'
import ScorePanel from '../components/ScorePanel.vue'
import { reportBehavior } from '../api/score'
import { md as markdownIt, extractHeadings } from '../utils/md'
import { message } from 'ant-design-vue'

const route = useRoute()
const router = useRouter()
const doc = ref(null)
const scorePanel = ref(null)

// ===== 阅读模式 =====
const readingMode = ref(false)
const sidebarCollapsed = ref(false)
const chapterList = ref([])
const chapterTree = ref([])
const tocItems = ref([])
const activeToc = ref('')

/** 提取标题数字前缀用于排序，无前缀返回 null */
function titleOrder(title) {
  const m = /^\s*(\d+)/.exec(title || '')
  return m ? Number(m[1]) : null
}

/** 解析 Markdown 中 ## 二级标题，生成 TOC（单一 slug 来源，与 h2 id 一致） */
function buildToc(contentMd) {
  return extractHeadings(contentMd, 'h2')
}

/** 加载同书所有层级文档（category likeRight 前缀，含部分/章 index 文档和叶子） */
async function loadChapters() {
  const cat = doc.value?.category
  if (!cat) { chapterList.value = []; chapterTree.value = []; return }
  try {
    // 书前缀 = category 前两段（如 教程/JavaScript），likeRight 拉整本书所有子层级
    const segs = cat.split('/').filter(Boolean)
    const bookPrefix = segs.slice(0, 2).join('/')
    const res = await listPersonalDocs('', bookPrefix, 'updatedAt', 'desc')
    const docs = (res.data || [])
      .filter(d => d.category && d.category.startsWith(bookPrefix))
    chapterTree.value = buildChapterTree(docs, bookPrefix)
    if (chapterTree.value.length === 0) {
      // 平铺结构（存量数据）：整本书都是叶子，直接按 title 排序
      chapterList.value = docs
        .filter(d => d.category === bookPrefix)
        .sort((a, b) => {
          const ao = titleOrder(a.title), bo = titleOrder(b.title)
          if (ao != null && bo != null) return ao - bo
          if (ao != null) return -1
          if (bo != null) return 1
          return new Date(a.createdAt) - new Date(b.createdAt)
        })
    } else {
      chapterList.value = flattenLeafDocs(chapterTree.value)
      // 自动展开当前文档所在章
      openChapters.value = new Set(findChapterPaths(chapterTree.value, doc.value.id))
    }
  } catch (e) {
    console.error('load chapters:', e)
    chapterTree.value = []
    chapterList.value = []
  }
}

/** 找出包含指定 docId 的所有章路径（用于自动展开） */
function findChapterPaths(tree, docId) {
  const paths = []
  const walk = (nodes, chapterPath) => {
    for (const n of nodes) {
      if (n.type === 'chapter') {
        if (n.children.some(c => c.id === docId)) paths.push(n.path)
        walk(n.children, n.path)
      } else if (n.children) {
        walk(n.children, chapterPath)
      }
    }
  }
  walk(tree, null)
  return paths
}

/**
 * 按 category 段数自适应分层组树。
 * 先统计本书最大段数 maxDepth：
 *   maxDepth ≤ 2 → 平铺结构（存量数据，category=书，title=文章）→ 返回空树，走平铺兜底
 *   maxDepth > 2 → 多层结构：leafDepth=maxDepth / chapterDepth=maxDepth-1 / partDepth=maxDepth-2
 * @returns [{ type: 'part', title, path, children: [{ type: 'chapter', title, desc, children: [leaf] }] }]
 */
function buildChapterTree(docs, bookCategory) {
  // 统计本书最大 category 段数
  let maxDepth = 0
  for (const d of docs) {
    const n = (d.category || '').split('/').filter(Boolean).length
    if (n > maxDepth) maxDepth = n
  }
  // 平铺结构（无层级）→ 全部当叶子，返回空树由平铺兜底渲染
  if (maxDepth <= 2) return []

  const leafDepth = maxDepth
  const chapterDepth = maxDepth - 1
  const partDepth = maxDepth - 2

  const parts = []
  const partMap = {}
  const chapterMap = {}
  const bookLeaves = [] // 段2 旧文档（未归并叶子），挂到书根

  // 第一遍：建章（chapterDepth 段）节点；段2 文档不当作部分，而是书根叶子
  for (const d of docs) {
    const segs = (d.category || '').split('/').filter(Boolean)
    if (segs.length === chapterDepth) {
      const path = d.category
      const node = { type: 'chapter', title: d.title, path, desc: d.summary || '', children: [] }
      chapterMap[path] = node
      if (partDepth >= 2) {
        const partPath = segs.slice(0, partDepth).join('/')
        if (!partMap[partPath]) {
          const pnode = { type: 'part', title: partPath.split('/').pop() || partPath, path: partPath, children: [] }
          partMap[partPath] = pnode
          parts.push(pnode)
        }
        partMap[partPath].children.push(node)
      } else {
        // 无部分层：章直接作为顶层
        parts.push(node)
      }
    } else if (segs.length === 2) {
      // 段2 = 书根旧文档（未归并），先收集，最后挂到书根部分下
      bookLeaves.push({ type: 'doc', id: d.id, title: d.title, path: d.category })
    }
  }

  // 第二遍：挂叶子（leafDepth 段）
  for (const d of docs) {
    const segs = (d.category || '').split('/').filter(Boolean)
    if (segs.length !== leafDepth) continue
    const chapterPath = segs.slice(0, chapterDepth).join('/')
    const chapter = chapterMap[chapterPath]
    if (chapter) {
      chapter.children.push({ type: 'doc', id: d.id, title: d.title, path: d.category })
    } else if (partDepth >= 2) {
      // 章不存在（无 index 文档）→ 尝试挂到对应部分下作为直接叶子
      const partPath = segs.slice(0, partDepth).join('/')
      const part = partMap[partPath]
      if (part) {
        part.children.push({ type: 'doc', id: d.id, title: d.title, path: d.category })
      }
    }
  }

  // 书根旧文档：挂到书前缀对应的部分下（若无部分则作为顶层）
  if (bookLeaves.length > 0) {
    const bookPath = (bookCategory || '').split('/').slice(0, partDepth).join('/') || bookCategory
    const rootPart = partMap[bookPath]
    if (rootPart) {
      rootPart.children.push(...bookLeaves)
    } else if (parts.length > 0) {
      // 有章无书根部分：把旧文档挂到第一个部分
      parts[0].children.push(...bookLeaves)
    } else {
      // 没有章：全部旧文档作为顶层（平铺）
      parts.push(...bookLeaves)
    }
  }

  // 排序：部分按 title 编号，章按 title 编号，叶子按 title 编号（无编号按 id 兜底）
  const sortByTitle = (a, b) => {
    const ao = titleOrder(a.title), bo = titleOrder(b.title)
    if (ao != null && bo != null) return ao - bo
    if (ao != null) return -1
    if (bo != null) return 1
    return (a.id ?? 0) - (b.id ?? 0)
  }
  parts.sort(sortByTitle)
  for (const p of parts) {
    p.children.sort(sortByTitle)
    for (const c of p.children) {
      if (c.children) c.children.sort(sortByTitle)
    }
  }
  return parts
}

/** 深度优先展平所有叶子文档（阅读顺序 + 翻页定位） */
function flattenLeafDocs(tree) {
  const flat = []
  const walk = (nodes) => {
    for (const n of nodes) {
      if (n.type === 'doc') {
        flat.push({ id: n.id, title: n.title })
      } else if (n.children) {
        walk(n.children)
      }
    }
  }
  walk(tree)
  return flat
}

/** 展开/收起章节 */
const openChapters = ref(new Set())
function toggleChapter(chapterPath) {
  const s = new Set(openChapters.value)
  if (s.has(chapterPath)) s.delete(chapterPath)
  else s.add(chapterPath)
  openChapters.value = s
}
function isChapterOpen(part, ch) {
  return openChapters.value.has(ch.path)
}

/** 判断是否进入阅读模式（自适应：所有文档都进，章节树按需显隐） */
function shouldReadingMode() {
  return true
}

function scrollToAnchor(slug) {
  activeToc.value = slug
  const el = document.getElementById('toc-' + slug)
  if (el) el.scrollIntoView({ behavior: 'smooth', block: 'start' })
}

/** 上一章 / 下一章（章节排序数组中的前后项） */
const prevChapter = computed(() => {
  if (!chapterList.value.length) return null
  const idx = chapterList.value.findIndex(c => c.id === doc.value?.id)
  return idx > 0 ? chapterList.value[idx - 1] : null
})
const nextChapter = computed(() => {
  if (!chapterList.value.length) return null
  const idx = chapterList.value.findIndex(c => c.id === doc.value?.id)
  return idx >= 0 && idx < chapterList.value.length - 1 ? chapterList.value[idx + 1] : null
})

const trustLevel = computed(() => {
  const map = { PUBLISHED: 'L1', DRAFT: 'L3', DRAFT_LOW: 'L4' }
  return map[doc.value?.status] ?? null
})

function formatDate(d) {
  if (!d) return ''
  const date = new Date(d)
  return `${date.getFullYear()}/${String(date.getMonth() + 1).padStart(2, '0')}/${String(date.getDate()).padStart(2, '0')}`
}

function renderMd(text) {
  // 锚点 id 已由 md.js 的 heading_open 规则注入（token 流提取，与 TOC 单一来源）
  return markdownIt.render(text || '')
}

/** 阅读模式内容：移除首个 # 一级标题，避免与 .reading-title 重复 */
function readingContent() {
  const raw = doc.value?.contentMd || ''
  const lines = raw.split(/\r?\n/)
  let start = 0
  // 跳过开头空行
  while (start < lines.length && lines[start].trim() === '') start++
  // 首行是 # 一级标题则移除
  if (start < lines.length && /^#\s+/.test(lines[start])) {
    return lines.slice(start + 1).join('\n')
  }
  return raw
}

async function load() {
  try {
    const res = await getPersonalDoc(route.params.id)
    doc.value = res.data
    // 状态重置（KeepAlive 下切文档不串内容）
    activeToc.value = ''
    tocItems.value = buildToc(res.data.contentMd)
    readingMode.value = shouldReadingMode()
    loadChapters()
    // 个人数仓：文档变更后刷新评分面板
    scorePanel.value?.load()
    // 个人数仓：停留埋点（切换文档时重置计时）
    startReadTimer()
    // 章节切换后回到顶部
    window.scrollTo(0, 0)
  } catch (e) {
    doc.value = { title: '加载失败', contentMd: '' }
  }
}

// ===== 个人数仓：停留埋点（读 >10s = 弱正样本） =====
let readTimer = null
const READ_THRESHOLD_MS = 10000

function startReadTimer() {
  clearTimeout(readTimer)
  readTimer = setTimeout(() => {
    if (doc.value?.id) {
      reportBehavior(doc.value.id, 'read').catch(() => {})
    }
  }, READ_THRESHOLD_MS)
}

/** 个人数仓：评分面板更新后回调 */
function onScoreUpdated() {
  // 预留：分数变化后可用于刷新列表排序等
}
async function exportMd() {
  const token = localStorage.getItem('token')
  const resp = await fetch(`/api/v1/kb/personal/docs/${route.params.id}/export.md`, {
    headers: {
      'Authorization': 'Bearer ' + token
    }
  })
  const blob = await resp.blob()
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url; a.download = `${doc.value.title || '文档'}.md`; a.click()
  URL.revokeObjectURL(url)
  message.success('导出成功')
}

// ===== Wiki 术语查询 =====
const wikiQuery = ref('')
const wikiCandidates = ref([])
const wikiEntity = ref(null)
const loadingWiki = ref(false)
const wikiError = ref('')

async function searchWiki() {
  const q = wikiQuery.value.trim()
  if (!q) return
  loadingWiki.value = true
  wikiError.value = ''
  wikiCandidates.value = []
  wikiEntity.value = null
  try {
    const r = await searchWikidata(q)
    wikiCandidates.value = r.data || []
    if (!wikiCandidates.value.length) wikiError.value = '未找到相关实体'
  } catch (e) {
    console.error('wiki search:', e)
    wikiError.value = 'Wiki 连接失败，请检查网络代理'
  } finally {
    loadingWiki.value = false
  }
}

async function selectWikiEntity(qid) {
  loadingWiki.value = true
  wikiError.value = ''
  try {
    const r = await getWikidataEntity(qid)
    wikiEntity.value = r.data
    wikiCandidates.value = []
  } catch (e) {
    console.error('wiki entity:', e)
    wikiError.value = 'Wiki 连接失败，请检查网络代理'
  } finally {
    loadingWiki.value = false
  }
}

// 选中正文即填充搜索框（≤30 字符，不自动搜索）
function onDocSelection() {
  const sel = window.getSelection().toString().trim()
  if (sel && sel.length <= 30) {
    wikiQuery.value = sel
  }
}

// 编辑模式
const editMode = ref(false)

// 沉思录隐藏开关：与个人知识库页面共享 localStorage 状态
const meditationHidden = computed(() => localStorage.getItem('meditationHidden') === '1')
const editTitle = ref('')
const editContent = ref('')
const editCategory = ref('')
const saving = ref(false)
const showPromotionCheck = ref(false)
const promotionTitle = ref('')
const promotionItems = ref([])
const promotionTip = ref('')

const otherCategories = [
  { value: 'Area/Health', label: '❤️ 健康管理' },
  { value: 'Area/Relationships', label: '🤝 人际关系' },
  { value: 'Area/Finance', label: '💰 个人财务' },
  { value: 'Area/Design', label: '🎨 设计品味' },
  { value: 'Project/', label: '📋 行动计划' }
]

// 编辑模式

// ===== 编辑模式 =====

function enterEdit() {
  editTitle.value = doc.value.title || ''
  editContent.value = doc.value.contentMd || ''
  editCategory.value = doc.value.category || ''
  showPromotionCheck.value = false
  editMode.value = true
}

function cancelEdit() {
  editMode.value = false
  showPromotionCheck.value = false
}

function onCategoryChange() {
  const oldCat = doc.value.category
  const newCat = editCategory.value
  if (oldCat === 'Crucible/原矿' && newCat === 'Crucible/坯料') {
    showPromotionCheck.value = true
    promotionTitle.value = '升级到坯料'
    promotionItems.value = [
      { text: '关掉原文，能用自己话讲明白吗？', checked: false, id: 'rewrite' },
      { text: '标注至少一条关联卡片链接 [[xxx]]', checked: false, id: 'link' }
    ]
    promotionTip.value = '坯料是你自己的话了。关掉原文重写一遍，再加一个 [[关联]]，它就不再是原矿了。'
  } else if (oldCat === 'Crucible/坯料' && newCat === 'Crucible/成品') {
    showPromotionCheck.value = true
    promotionTitle.value = '升级到成品'
    promotionItems.value = [
      { text: '能和至少两张其它坯料卡片拼出新结论吗？', checked: false, id: 'react' },
      { text: '不给引用也能让别人看明白吗？', checked: false, id: 'standalone' },
      { text: '读完这篇，你自己的行为会改变吗？', checked: false, id: 'action' }
    ]
    promotionTip.value = '成品不是整理过的知识，是有行为指向的结论。'
  } else {
    showPromotionCheck.value = false
  }
}

async function saveEdit() {
  saving.value = true
  try {
    await updatePersonalDoc(route.params.id, {
      title: editTitle.value,
      contentMd: editContent.value,
      category: editCategory.value
    })
    message.success('已保存')
    editMode.value = false
    showPromotionCheck.value = false
    load()
  } catch (e) {
    message.error('保存失败: ' + (e.response?.data?.message || e.message))
  } finally {
    saving.value = false
  }
}

function viewDoc(id) {
  router.push("/kb/personal/" + id)
}

onMounted(() => {
  load()
  // 正文选中文字自动填充 Wiki 搜索框
  document.addEventListener('selectionchange', onDocSelection)
})

// 组件卸载时移除监听 + 清除停留计时（KeepAlive 不卸载，切路由时清理）
onBeforeUnmount(() => {
  document.removeEventListener('selectionchange', onDocSelection)
  clearTimeout(readTimer)
})

// 路由参数变化时重新加载（章节树点击切换文档）
watch(() => route.params.id, () => {
  load()
})</script>

<style scoped>
.doc-detail {
  max-width: var(--content-narrow);
  margin: 0 auto;
  padding-bottom: var(--space-2xl);
}

/* 阅读模式：容器放开，让三栏占满内容区宽度，章节树贴左 */
.doc-detail.reading-active {
  max-width: none;
  margin: 0;
}

/* ===== 阅读模式：三栏布局 ===== */
/* 去掉容器上限：正文在章节树右侧到屏幕右缘之间居中 */
.reading-layout {
  display: flex;
  gap: var(--space-lg);
  align-items: flex-start;
  width: 100%;
}

/* 左栏：章节树 */
.chapter-sidebar {
  flex: 0 0 240px;
  position: sticky;
  top: var(--space-lg);
  max-height: calc(100vh - 2 * var(--space-lg));
  overflow-y: auto;
  border-right: 1px solid var(--border-muted);
  padding-right: var(--space-md);
  transition: flex-basis 0.2s ease;
}
.chapter-sidebar.collapsed {
  flex-basis: 40px;
  padding-right: 0;
}
.chapter-sidebar.collapsed .chapter-tree-title span,
.chapter-sidebar.collapsed .chapter-item,
.chapter-sidebar.collapsed .chapter-empty {
  display: none;
}
.chapter-tree-title {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: var(--text-sm);
  font-weight: 600;
  color: var(--text-secondary);
  margin-bottom: var(--space-sm);
}
.chapter-collapse-btn {
  border: none;
  background: none;
  cursor: pointer;
  color: var(--text-muted);
  font-size: 16px;
  padding: 0 4px;
}
.chapter-collapse-btn:hover { color: var(--primary); }
.chapter-empty {
  font-size: var(--text-xs);
  color: var(--text-muted);
  padding: var(--space-sm) 0;
}
.chapter-item {
  padding: 6px 10px;
  border-radius: var(--border-radius-sm);
  cursor: pointer;
  font-size: var(--text-sm);
  color: var(--text-secondary);
  line-height: 1.4;
  margin-bottom: 2px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.chapter-item:hover {
  background: var(--bg-muted);
  color: var(--text-primary);
}
.chapter-item.active {
  background: var(--primary-bg);
  color: var(--primary);
  font-weight: 600;
}

/* 多层目录：部分 / 章 / 节 */
.tree-part {
  margin-bottom: var(--space-sm);
}
.tree-part-title {
  font-size: var(--text-xs);
  font-weight: 700;
  color: var(--text-secondary);
  text-transform: uppercase;
  letter-spacing: 0.04em;
  padding: var(--space-sm) 0 var(--space-xs);
  border-bottom: 1px solid var(--border-muted);
  margin-bottom: var(--space-xs);
}
.tree-chapter {
  margin-bottom: 2px;
}
.tree-chapter-title {
  display: flex;
  align-items: center;
  gap: 4px;
  padding: 5px 8px;
  border-radius: var(--border-radius-sm);
  cursor: pointer;
  font-size: var(--text-xs);
  font-weight: 600;
  color: var(--text-secondary);
}
.tree-chapter-title:hover {
  background: var(--bg-muted);
  color: var(--text-primary);
}
.tree-arrow {
  font-size: 10px;
  color: var(--text-muted);
  transition: transform 0.15s ease;
  flex-shrink: 0;
}
.tree-arrow.open {
  transform: rotate(90deg);
}
.tree-chapter-desc {
  font-size: 11px;
  color: var(--text-muted);
  line-height: 1.5;
  padding: 0 8px var(--space-xs);
}
.tree-chapter-items {
  padding-left: var(--space-sm);
}
.tree-chapter-items .chapter-item {
  font-size: var(--text-xs);
  padding: 4px 8px;
}

/* 中央：阅读列（860px，margin auto 在章节树与右缘之间居中） */
.reading-main {
  flex: 0 1 860px;
  min-width: 0;
  margin: 0 auto;
}
.reading-topbar {
  display: flex;
  align-items: center;
  gap: var(--space-sm);
  margin-bottom: var(--space-sm);
}
.reading-topbar .back-btn {
  flex-shrink: 0;
  color: var(--text-muted);
  font-size: var(--text-xs);
  padding: 4px 6px;
}
.reading-title {
  flex: 1;
  min-width: 0;
  font-size: 24px;
  font-weight: 700;
  color: var(--text-primary);
  line-height: 1.3;
}
.reading-actions {
  display: flex;
  align-items: center;
  gap: var(--space-xs);
  flex-shrink: 0;
}
.reading-actions .trust-badge {
  font-size: var(--text-xs);
  font-weight: 600;
  padding: 2px 8px;
  border-radius: 10px;
}
.reading-actions .badge-published { color: var(--color-success, #16a34a); background: var(--color-success-bg, #dcfce7); }
.reading-actions .badge-draft { color: #d97706; background: #fef3c7; }
.reading-actions .badge-draft-low { color: #6b7280; background: #f3f4f6; }
.reading-meta {
  display: flex;
  gap: var(--space-sm);
  font-size: var(--text-xs);
  color: var(--text-muted);
  margin-bottom: var(--space-lg);
  padding-bottom: var(--space-md);
  border-bottom: 1px solid var(--border-muted);
}

/* 个人数仓：阅读模式评分面板（纸张色调，不抢正文） */
.reading-score-section {
  margin: -var(--space-md) 0 var(--space-lg);
  padding: var(--space-sm) var(--space-md);
  background: rgba(245, 240, 232, 0.5);
  border: 1px solid var(--border-muted);
  border-radius: 6px;
}

/* 阅读模式：翻页导航 */
.reading-pager {
  display: flex;
  justify-content: space-between;
  gap: var(--space-md);
  margin-top: var(--space-2xl);
  padding-top: var(--space-md);
  border-top: 1px solid var(--border-muted);
}
.pager-btn {
  display: flex;
  align-items: center;
  gap: 6px;
  max-width: 50%;
  color: var(--text-secondary);
  font-size: var(--text-sm);
  text-align: left;
}
.pager-btn.next {
  justify-content: flex-end;
  text-align: right;
}
.pager-btn:hover { color: var(--primary); }
.pager-arrow { flex-shrink: 0; color: var(--primary); font-weight: 600; }
.pager-text {
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.pager-placeholder {
  flex: 1;
  max-width: 50%;
}

/* 右栏：TOC */
.toc-sidebar {
  flex: 0 0 200px;
  position: sticky;
  top: var(--space-lg);
  max-height: calc(100vh - 2 * var(--space-lg));
  overflow-y: auto;
  border-left: 1px solid var(--border-muted);
  padding-left: var(--space-md);
}
.toc-title {
  font-size: var(--text-xs);
  font-weight: 600;
  color: var(--text-muted);
  text-transform: uppercase;
  letter-spacing: 0.05em;
  margin-bottom: var(--space-sm);
}
.toc-item {
  padding: 4px 8px;
  border-radius: var(--border-radius-sm);
  cursor: pointer;
  font-size: var(--text-xs);
  color: var(--text-secondary);
  line-height: 1.4;
  margin-bottom: 2px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.toc-item:hover {
  background: var(--bg-muted);
  color: var(--text-primary);
}
.toc-item.active {
  color: var(--primary);
  font-weight: 600;
}

/* ===== Wiki 术语查询 ===== */
.wiki-query {
  margin-top: var(--space-lg);
  padding-top: var(--space-md);
  border-top: 1px solid var(--border-muted);
}
.wiki-query-title {
  font-size: var(--text-xs);
  font-weight: 600;
  color: var(--text-muted);
  margin-bottom: var(--space-sm);
}
.wiki-query-input {
  display: flex;
  gap: 4px;
  margin-bottom: var(--space-sm);
}
.wiki-query-input input {
  flex: 1;
  min-width: 0;
  border: 1px solid var(--border-color);
  border-radius: var(--border-radius-sm);
  padding: 5px 8px;
  font-size: var(--text-xs);
  color: var(--text-primary);
  background: var(--bg-card);
  outline: none;
}
.wiki-query-input input:focus {
  border-color: var(--primary);
}
.wiki-search-btn {
  border: 1px solid var(--border-color);
  background: var(--bg-muted);
  border-radius: var(--border-radius-sm);
  padding: 5px 10px;
  font-size: var(--text-xs);
  color: var(--text-secondary);
  cursor: pointer;
}
.wiki-search-btn:hover {
  color: var(--primary);
  border-color: var(--primary);
}
.wiki-loading, .wiki-error {
  font-size: var(--text-xs);
  color: var(--text-muted);
  padding: var(--space-sm) 0;
}
.wiki-error { color: #d97706; }
.wiki-candidates {
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.wiki-candidate {
  border: 1px solid var(--border-muted);
  border-radius: var(--border-radius-sm);
  padding: 6px 8px;
  cursor: pointer;
  transition: all 0.15s;
}
.wiki-candidate:hover {
  border-color: var(--primary);
  background: var(--primary-bg);
}
.wiki-candidate-label {
  font-size: var(--text-xs);
  font-weight: 600;
  color: var(--text-primary);
}
.wiki-candidate-desc {
  font-size: 11px;
  color: var(--text-muted);
  margin-top: 2px;
  line-height: 1.4;
}
.wiki-qid {
  font-size: 10px;
  color: var(--text-muted);
  font-family: var(--font-mono);
}
.wiki-entity-card {
  border: 1px solid var(--border-muted);
  border-radius: var(--border-radius-sm);
  padding: 10px 12px;
  background: var(--bg-card);
}
.wiki-entity-label {
  font-size: var(--text-sm);
  font-weight: 700;
  color: var(--text-primary);
  margin-bottom: 4px;
}
.wiki-entity-desc {
  font-size: var(--text-xs);
  color: var(--text-secondary);
  line-height: 1.5;
  margin-bottom: 8px;
}
.wiki-rel-group {
  margin-bottom: 8px;
}
.wiki-rel-label {
  font-size: 11px;
  color: var(--primary);
  font-weight: 600;
  margin-bottom: 3px;
}
.wiki-rel-items {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
}
.wiki-rel-item {
  font-size: 11px;
  color: var(--text-secondary);
  border: 1px solid var(--border-muted);
  border-radius: 4px;
  padding: 2px 6px;
  text-decoration: none;
  transition: all 0.15s;
}
.wiki-rel-item:hover {
  color: var(--primary);
  border-color: var(--primary);
}
.wiki-wd-link {
  display: block;
  margin-top: 8px;
  font-size: 11px;
  color: var(--primary);
  text-decoration: none;
}
.wiki-wd-link:hover { text-decoration: underline; }

/* 窄屏降级：隐藏右栏 TOC，保住正文阅读线 */
@media (max-width: 1600px) {
  .toc-sidebar { display: none; }
}
@media (max-width: 1180px) {
  .chapter-sidebar { display: none; }
}

/* 顶栏 */
.doc-topbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: var(--space-lg);
  padding-bottom: var(--space-md);
  border-bottom: 1px solid var(--border-color);
}
.back-btn {
  display: flex;
  align-items: center;
  gap: 4px;
  color: var(--text-secondary);
  font-size: var(--text-sm);
  font-weight: 500;
  padding: 4px 8px;
}
.back-btn:hover { color: var(--primary); }
.doc-topbar-right {
  display: flex;
  align-items: center;
  gap: var(--space-sm);
}
.trust-badge {
  font-size: var(--text-xs);
  font-weight: 600;
  padding: 2px 8px;
  border-radius: 10px;
}
.trust-badge.badge-published {
  color: var(--color-success, #16a34a);
  background: var(--color-success-bg, #dcfce7);
}
.trust-badge.badge-draft {
  color: #d97706;
  background: #fef3c7;
}
.trust-badge.badge-draft-low {
  color: #6b7280;
  background: #f3f4f6;
}
.doc-action {
  color: var(--text-muted);
  display: flex;
  align-items: center;
  gap: 4px;
  font-size: var(--text-xs);
}
.doc-action:hover { color: var(--primary); }

/* 标题区 */
.doc-header {
  margin-bottom: var(--space-xl);
}

/* 个人数仓：评分面板 */
.doc-score-section {
  margin: -8px 0 var(--space-lg);
  padding: 10px 12px;
  background: rgba(255,255,255,0.6);
  border: 1px solid var(--border, #e2e8f0);
  border-radius: 8px;
}
.doc-title {
  font-size: 26px;
  font-weight: 700;
  color: var(--text-primary);
  line-height: 1.3;
  margin: 0 0 var(--space-md);
}
.doc-meta {
  display: flex;
  gap: var(--space-lg);
  margin-bottom: var(--space-sm);
}
.doc-meta-item {
  display: flex;
  gap: var(--space-xs);
  font-size: var(--text-sm);
}
.meta-label {
  color: var(--text-muted);
  font-weight: 500;
}
.meta-value {
  color: var(--text-secondary);
}
.doc-tags {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-xs);
}
.doc-tag {
  font-size: var(--text-xs);
  color: var(--primary);
  background: var(--primary-bg);
  padding: 2px 8px;
  border-radius: 10px;
  font-weight: 500;
}

/* 正文 */
.doc-content {
  line-height: 1.8;
  font-size: var(--text-lg);
  color: var(--text-primary);
}
.doc-content :deep(.md-h1) {
  font-size: 24px;
  font-weight: 700;
  margin: var(--space-xl) 0 var(--space-md);
  padding-bottom: var(--space-xs);
  border-bottom: 1px solid var(--border-muted);
}
.doc-content :deep(.md-h2) {
  font-size: 20px;
  font-weight: 600;
  margin: var(--space-xl) 0 var(--space-sm);
}
.doc-content :deep(.md-h3) {
  font-size: 17px;
  font-weight: 600;
  margin: var(--space-lg) 0 var(--space-sm);
}
.doc-content :deep(.md-p) {
  margin: 0 0 var(--space-md);
}
.doc-content :deep(.md-code) {
  background: rgba(0,0,0,0.04);
  padding: 2px 6px;
  border-radius: 4px;
  font-size: var(--text-sm);
  font-family: var(--font-mono);
}
.doc-content :deep(.md-pre) {
  background: #1e293b;
  color: #e2e8f0;
  padding: var(--space-md);
  border-radius: var(--border-radius-sm);
  overflow-x: auto;
  margin: var(--space-md) 0;
  font-size: var(--text-sm);
  line-height: 1.6;
  position: relative;
}
.doc-content :deep(.md-fence) {
  background: none;
  padding: 0;
  color: inherit;
  font-size: inherit;
  display: block;
}
.doc-content :deep(.md-lang-tag) {
  position: absolute;
  top: 6px;
  right: 10px;
  font-size: 11px;
  line-height: 1;
  font-family: var(--font-mono);
  color: #64748b;
  background: rgba(148, 163, 184, 0.12);
  padding: 3px 8px;
  border-radius: 4px;
  user-select: none;
}
.doc-content :deep(.md-blockquote) {
  border-left: 3px solid var(--primary);
  padding: var(--space-xs) var(--space-md);
  margin: var(--space-md) 0;
  background: var(--bg-muted);
  border-radius: 0 var(--border-radius-sm) var(--border-radius-sm) 0;
  color: var(--text-secondary);
}
.doc-content :deep(.md-ul), .doc-content :deep(.md-ol) {
  padding-left: var(--space-lg);
  margin: var(--space-sm) 0;
}
.doc-content :deep(.md-li) {
  margin-bottom: var(--space-xs);
}
.doc-content :deep(.md-link) {
  color: var(--primary);
  text-decoration: none;
}
.doc-content :deep(.md-link:hover) {
  text-decoration: underline;
}
.doc-content :deep(.md-img) {
  max-width: 100%;
  border-radius: var(--border-radius-sm);
  margin: var(--space-md) 0;
}
.doc-content :deep(.md-table) {
  width: 100%;
  border-collapse: collapse;
  margin: var(--space-md) 0;
  font-size: var(--text-sm);
}
.doc-content :deep(.md-th), .doc-content :deep(.md-td) {
  padding: var(--space-xs) var(--space-sm);
  border: 1px solid var(--border-color);
  text-align: left;
}
.doc-content :deep(.md-th) {
  background: var(--bg-muted);
  font-weight: 600;
}

/* 底部 */
.doc-footer {
  margin-top: var(--space-2xl);
}
.footer-line {
  height: 1px;
  background: var(--border-color);
  margin-bottom: var(--space-md);
}
.footer-info {
  display: flex;
  gap: var(--space-xs);
  font-size: var(--text-sm);
  color: var(--text-muted);
}

.doc-loading {
  display: flex;
  justify-content: center;
  padding: var(--space-2xl) 0;
}

/* 编辑模式 */
.doc-edit { padding: var(--space-md); }
.edit-field { margin-bottom: var(--space-md); }
.edit-label {
  display: block;
  font-size: var(--text-xs);
  font-weight: 600;
  color: var(--text-secondary);
  margin-bottom: var(--space-xxs);
  text-transform: uppercase;
  letter-spacing: 0.5px;
}
.edit-input, .edit-select, .edit-textarea {
  width: 100%;
  padding: 8px 10px;
  font-size: var(--text-sm);
  border: 1px solid var(--border-color);
  border-radius: var(--border-radius-sm);
  background: var(--bg-card);
  color: var(--text-primary);
  outline: none;
  font-family: inherit;
}
.edit-input:focus, .edit-select:focus, .edit-textarea:focus {
  border-color: var(--primary);
  box-shadow: 0 0 0 3px rgba(79,70,229,0.08);
}
.edit-textarea { line-height: 1.6; resize: vertical; min-height: 300px; }
.edit-actions { display: flex; justify-content: flex-end; gap: var(--space-xs); margin-top: var(--space-md); }

/* 升级检查清单 */
.promotion-check {
  background: var(--primary-bg);
  border: 1px solid var(--primary);
  border-radius: var(--border-radius-sm);
  padding: var(--space-md);
  margin-bottom: var(--space-md);
}
.check-title {
  font-size: var(--text-sm);
  font-weight: 600;
  color: var(--primary);
  margin-bottom: var(--space-sm);
}
.check-item {
  display: flex;
  align-items: center;
  gap: var(--space-xs);
  font-size: var(--text-sm);
  color: var(--text-primary);
  margin-bottom: var(--space-xxs);
  cursor: pointer;
}
.check-item input { cursor: pointer; }
.check-tip {
  font-size: var(--text-xs);
  color: var(--text-secondary);
  margin-top: var(--space-xs);
  font-style: italic;
}
</style>
