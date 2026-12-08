<template>
  <div class="kb-page">
    <!-- 头部 -->
    <div class="kb-header">
      <div class="kb-header-left">
        <h1 class="kb-title">个人知识库</h1>
      </div>
      <div class="kb-header-right">
        <div class="kb-search">
          <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="#94a3b8" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><circle cx="11" cy="11" r="8"/><line x1="21" y1="21" x2="16.65" y2="16.65"/></svg>
          <input v-model="keyword" placeholder="搜索笔记..." class="search-input" @keyup.enter="loadDocs" />
          <span class="search-hint">⌘K</span>
        </div>
        <div class="sort-select">
          <span class="sort-label">排序</span>
          <select v-model="sortBy" @change="loadDocs" class="sort-dropdown">
            <option value="updatedAt">最近更新</option>
            <option value="createdAt">最早创建</option>
            <option value="title">标题 A-Z</option>
          </select>
        </div>
        <a-button @click="selectionMode = !selectionMode" :type="selectionMode ? 'primary' : 'default'" danger size="small">
          <template #icon><CheckOutlined v-if="selectionMode" /><DeleteOutlined v-else /></template>
          {{ selectionMode ? '取消' : '批量' }}
        </a-button>
        <a-button @click="toggleHiddenView" size="small">
          <template #icon><EyeInvisibleOutlined v-if="!hiddenView" /><EyeOutlined v-else /></template>
          {{ hiddenView ? '返回列表' : `已隐藏 ${hiddenDocIds.size}` }}
        </a-button>
        <input ref="fileInput" type="file" accept=".md" style="display:none" @change="onFileSelected" />
        <a-button @click="$refs.fileInput.click()" :loading="importing" size="small">
          <template #icon><UploadOutlined /></template>
          导入
        </a-button>
        <a-button type="primary" @click="showCreate = true" size="small">
          <template #icon><PlusOutlined /></template>
          新建
        </a-button>
      </div>
    </div>

    <!-- 分类筛选栏 -->
    <div class="category-bar">
      <button class="cat-chip" :class="{ active: activeCategory === '' }" @click="selectCategory('')">
        全部<span class="cat-count">{{ totalCount }}</span>
      </button>
      <template v-for="g in categoryGroups" :key="g.key">
        <button
          v-if="!meditationHidden || g.key !== 'Meditation'"
          class="cat-chip" :class="{ active: activeCategory === g.key }"
          @click="selectCategory(g.key)">
          <span class="cat-icon">{{ g.icon }}</span>{{ g.label }}<span class="cat-count">{{ g.count }}</span>
        </button>
        <button v-if="g.key === 'Meditation'" class="meditation-hide-btn"
          :title="meditationHidden ? '显示沉思录' : '隐藏沉思录'"
          @click="toggleMeditationHidden">
          <EyeInvisibleOutlined v-if="meditationHidden" style="font-size: 11px" />
          <EyeOutlined v-else style="font-size: 11px" />
        </button>
      </template>
    </div>

    <!-- 文档列表 -->
    <div class="kb-grid">
      <div v-if="visibleDocs.length === 0 && !loading" class="grid-empty">
        <div class="empty-icon">{{ hiddenView ? '🕶️' : (meditationHidden ? '🙈' : '📝') }}</div>
        <div class="empty-text">{{ hiddenView ? '暂无隐藏文档' : (meditationHidden ? '沉思录相关内容已隐藏' : (activeCategory ? '该分类下暂无笔记' : '还没有笔记')) }}</div>
        <div v-if="!activeCategory && !meditationHidden && !hiddenView" class="empty-hint">在对话中点击「提取」可将知识点沉淀到这里</div>
      </div>
      <div v-for="item in visibleDocs" :key="item.id" class="kb-card"
        :class="[
          { 'kb-card-selected': selectedIds.has(item.id) },
          'tier-' + getTier(item.category)
        ]">
        <button v-if="!hiddenView" class="kb-card-hide" @click.stop="hideDoc(item)" title="隐藏文档">
          <EyeInvisibleOutlined style="font-size: 11px" />
        </button>
        <button v-else class="kb-card-hide kb-card-restore" @click.stop="unhideDoc(item)" title="恢复显示">
          <EyeOutlined style="font-size: 11px" />
        </button>
        <button class="kb-card-delete" @click.stop="deleteDoc(item)" title="删除笔记">✕</button>
        <div class="kb-card-inner" @click="openDoc(item.id)">
          <div class="kb-card-checkbox" v-if="selectionMode" @click.stop="toggleSelect(item.id)">
            <div class="kb-checkbox-box" :class="{ checked: selectedIds.has(item.id) }">
              <CheckOutlined v-if="selectedIds.has(item.id)" style="font-size: 11px; color: #fff;" />
            </div>
          </div>
          <div class="kb-card-title">{{ item.title || '无标题' }}</div>
          <div class="kb-card-desc">{{ item.summary || item.contentMd?.slice(0, 120) || '' }}</div>
          <div class="kb-card-footer">
            <div class="kb-card-tags">
              <span v-if="item.category" class="kb-tag cat-badge" :style="catBadgeStyle(item.category)">{{ catLabel(item.category) }}</span>
              <span v-if="item.tags" v-for="t in tagList(item.tags)" :key="t" class="kb-tag">{{ t }}</span>
            </div>
            <div class="kb-card-meta">
              <span v-if="cardScore(item)" class="score-badge" :style="{ color: scoreColor(cardScore(item)) }" :title="scoreTitle(item)">
                {{ fmtScore(cardScore(item)) }}<span v-if="cardScore(item).manual" class="score-mark">✎</span>
              </span>
              <span class="tier-label" :class="'tier-' + getTier(item.category)">{{ tierName(item.category) }}</span>
              <span class="kb-date">{{ formatDate(item.updatedAt) }}</span>
            </div>
          </div>
        </div>
      </div>
    </div>

    <!-- 批量操作栏 -->
    <transition name="fade">
      <div v-if="selectionMode && selectedIds.size > 0" class="kb-batch-bar">
        <span class="batch-count">已选 {{ selectedIds.size }} 项</span>
        <a-button size="small" danger @click="batchDelete" :loading="batchDeleting"><template #icon><DeleteOutlined /></template>删除选中</a-button>
        <a-button size="small" @click="selectedIds.clear()">取消选择</a-button>
      </div>
    </transition>

    <!-- 新建弹窗 -->
    <a-modal v-model:open="showCreate" title="新建笔记" @ok="createDoc" okText="创建" width="600px">
      <a-form layout="vertical">
        <a-form-item label="标题">
          <a-input v-model:value="newDoc.title" placeholder="笔记标题" />
        </a-form-item>
        <a-form-item label="分类">
          <select v-model="newDoc.category" class="form-select">
            <template v-for="g in categoryOptions" :key="g.label">
              <optgroup v-if="!meditationHidden || g.label !== '沉思录'" :label="g.label">
                <option v-for="opt in g.children" :key="opt.value" :value="opt.value">{{ opt.label }}</option>
              </optgroup>
            </template>
          </select>
        </a-form-item>
        <a-form-item label="内容 (Markdown)">
          <a-textarea v-model:value="newDoc.contentMd" :rows="10" placeholder="用 Markdown 写笔记..." />
        </a-form-item>
      </a-form>
    </a-modal>
  </div>
</template>

<script setup>
import { ref, watch, onMounted, reactive, computed } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { listPersonalDocs, createPersonalDoc, deletePersonalDoc, importMd, listCategories } from '../api/kb'
import { batchMeta } from '../api/score'
import { PlusOutlined, DeleteOutlined, CheckOutlined, UploadOutlined, EyeOutlined, EyeInvisibleOutlined } from '@ant-design/icons-vue'
import { message } from 'ant-design-vue'

const router = useRouter()
const route = useRoute()
const docs = ref([])
const keyword = ref('')
const loading = ref(false)
const showCreate = ref(false)
const newDoc = ref({ title: '', category: 'Crucible/原矿', contentMd: '' })
const selectionMode = ref(false)
const selectedIds = reactive(new Set())
const batchDeleting = ref(false)
const fileInput = ref(null)
const importing = ref(false)
const activeCategory = ref('')
const sortBy = ref('updatedAt')
const totalCount = computed(() => docs.value.length)

// 沉思录隐藏开关：点眼睛按钮切换，隐藏时所有沉思录相关内容不显示
const meditationHidden = ref(localStorage.getItem('meditationHidden') === '1')
function toggleMeditationHidden() {
  meditationHidden.value = !meditationHidden.value
  localStorage.setItem('meditationHidden', meditationHidden.value ? '1' : '0')
}
function isMeditationCategory(cat) {
  return !!cat && (cat === 'Meditation' || cat.startsWith('Meditation/'))
}

// 指定文档隐藏：hiddenDocIds 持久化，hiddenView 切换已隐藏列表
const hiddenDocIds = ref(new Set(JSON.parse(localStorage.getItem('hiddenDocIds') || '[]')))
const hiddenView = ref(false)
function saveHiddenIds() {
  localStorage.setItem('hiddenDocIds', JSON.stringify([...hiddenDocIds.value]))
}
function hideDoc(item) {
  hiddenDocIds.value.add(item.id)
  saveHiddenIds()
  message.success(`已隐藏「${item.title || '无标题'}」，可在右上角「已隐藏」中恢复`)
}
function unhideDoc(item) {
  hiddenDocIds.value.delete(item.id)
  saveHiddenIds()
  message.success('已恢复显示')
}
function toggleHiddenView() {
  hiddenView.value = !hiddenView.value
  if (hiddenView.value) {
    // 进入隐藏视图：切到全部，拉全量文档
    activeCategory.value = ''
    keyword.value = ''
    loadDocs()
  }
}

const visibleDocs = computed(() => {
  if (hiddenView.value) {
    return docs.value.filter(d => hiddenDocIds.value.has(d.id))
  }
  let list = docs.value
  if (meditationHidden.value) list = list.filter(d => !isMeditationCategory(d.category))
  return list.filter(d => !hiddenDocIds.value.has(d.id))
})

// 分类分组统计
const categoryGroups = ref([
  { key: 'Area', label: '生命领域', icon: '🌱', count: 0 },
  { key: 'Project', label: '行动计划', icon: '📋', count: 0 },
  { key: 'Crucible', label: '知识熔炉', icon: '⚒️', count: 0 },
  { key: 'Meditation', label: '沉思录', icon: '🌙', count: 0 }
])

const parentMap = { 'Area': '生命领域', 'Project': '行动计划', 'Crucible': '知识熔炉', 'Meditation': '沉思录' }

const categoryOptions = [
  { label: '生命领域', children: [
    { value: 'Area/Health', label: '❤️ 健康管理' },
    { value: 'Area/Relationships', label: '🤝 人际关系' },
    { value: 'Area/Finance', label: '💰 个人财务' },
    { value: 'Area/Design', label: '🎨 设计品味' }
  ]},
  { label: '行动计划', children: [
    { value: 'Project/', label: '📋 新建项目...' }
  ]},
  { label: '知识熔炉', children: [
    { value: 'Crucible/原矿', label: '⛏️ 原矿（待加工）' },
    { value: 'Crucible/坯料', label: '🧱 坯料（单卡片）' },
    { value: 'Crucible/成品', label: '✨ 成品（MOC/长文）' }
  ]},
  { label: '沉思录', children: [
    { value: 'Meditation', label: '🌙 沉思录' }
  ]}
]

function catLabel(cat) {
  if (!cat) return ''
  const m = {
    'Area/Health': '❤️ 健康', 'Area/Relationships': '🤝 关系', 'Area/Finance': '💰 财务', 'Area/Design': '🎨 品味',
    'Crucible/原矿': '⛏️ 原矿', 'Crucible/坯料': '🧱 坯料', 'Crucible/成品': '✨ 成品',
    'Meditation': '🌙 沉思'
  }
  if (m[cat]) return m[cat]
  if (cat.startsWith('Project/')) return '📋 ' + cat.slice(8)
  return cat
}

function catBadgeStyle(cat) {
  const m = {
    'Crucible/原矿': { bg: '#f1f5f9', text: '#64748b' },
    'Crucible/坯料': { bg: '#fffbeb', text: '#d97706' },
    'Crucible/成品': { bg: '#eef2ff', text: '#4f46e5' },
    'Meditation': { bg: '#f5f3ff', text: '#8b5cf6' }
  }
  if (m[cat]) return { background: m[cat].bg, color: m[cat].text }
  const prefix = cat?.split('/')[0] || ''
  const colors = { 'Area': '#4f46e5', 'Project': '#f59e0b' }
  return { background: (colors[prefix] || '#64748b') + '15', color: colors[prefix] || '#64748b' }
}

function getTier(cat) {
  if (!cat) return ''
  if (cat.startsWith('Crucible/原矿')) return 'ore'
  if (cat.startsWith('Crucible/坯料')) return 'ingot'
  if (cat.startsWith('Crucible/成品')) return 'product'
  return ''
}

function tierName(cat) {
  if (!cat) return ''
  if (cat.startsWith('Crucible/原矿')) return '原矿'
  if (cat.startsWith('Crucible/坯料')) return '坯料'
  if (cat.startsWith('Crucible/成品')) return '成品'
  return ''
}

function tagList(tags) {
  if (!tags) return []
  if (typeof tags === 'string') {
    return tags.split(',').map(t => t.trim()).filter(t => t && t !== 'ai-extracted')
  }
  return []
}

function formatDate(d) {
  if (!d) return ''
  const date = new Date(d)
  const now = new Date()
  const diff = Math.floor((now - date) / (1000 * 60 * 60 * 24))
  if (diff === 0) return '今天'
  if (diff === 1) return '昨天'
  return `${date.getFullYear()}/${String(date.getMonth() + 1).padStart(2, '0')}/${String(date.getDate()).padStart(2, '0')}`
}

function selectCategory(key) {
  activeCategory.value = key
  loadDocs()
}

async function loadDocs() {
  loading.value = true
  try {
    const r = await listPersonalDocs(
      keyword.value || undefined,
      activeCategory.value || undefined,
      sortBy.value,
      'desc'
    )
    docs.value = r.data || []
    loadScores()
  } catch { docs.value = [] }
  loading.value = false
}

// 个人数仓：批量拉取列表分数
const scoreMap = ref({})
async function loadScores() {
  const ids = docs.value.map(d => d.id)
  if (!ids.length) { scoreMap.value = {}; return }
  try {
    const r = await batchMeta(ids)
    scoreMap.value = r.data || {}
  } catch { scoreMap.value = {} }
}

function cardScore(item) {
  const m = scoreMap.value[item.id]
  if (!m) return null
  // manual 优先展示，其次计算分
  if (m.manual != null) return { score: m.manual, manual: true, stage: m.stage }
  return { score: m.score, manual: false, stage: m.stage }
}

function scoreColor(s) {
  if (!s || s.score <= 0) return '#cbd5e1'   // 休眠/未评估
  if (s.score >= 0.7) return '#16a34a'
  if (s.score >= 0.5) return '#d97706'
  return '#94a3b8'
}

function fmtScore(s) {
  if (!s || s.score == null) return ''
  return Number(s.score).toFixed(2)
}

function scoreTitle(item) {
  const m = scoreMap.value[item.id]
  if (!m) return '未评估'
  const parts = []
  parts.push('计算分: ' + (m.score != null ? Number(m.score).toFixed(2) : '—'))
  if (m.manual != null) parts.push('手动分: ' + Number(m.manual).toFixed(2))
  parts.push('阶段: ' + (m.stage || '—'))
  if (m.ideal != null) parts.push('理想分: ' + Number(m.ideal).toFixed(2))
  return parts.join(' | ')
}

async function loadCategoryCounts() {
  try {
    const r = await listCategories()
    const raw = r.data || []
    const counts = {}
    for (const row of raw) {
      if (!row) continue
      const cat = row.category
      if (!cat) continue
      const prefix = cat.split('/')[0]
      counts[prefix] = (counts[prefix] || 0) + 1
    }
    for (const g of categoryGroups.value) {
      g.count = counts[g.key] || 0
    }
  } catch { /* ignore */ }
}

async function onFileSelected(e) {
  const file = e.target.files[0]
  if (!file) return
  importing.value = true
  try {
    await importMd(file)
    message.success(`已导入: ${file.name}`)
    loadDocs()
    loadCategoryCounts()
  } catch (err) {
    message.error("导入失败: " + (err.response?.data?.message || err.message))
  } finally {
    importing.value = false
    if (fileInput.value) fileInput.value.value = ""
  }
}

async function createDoc() {
  if (!newDoc.value.title.trim()) { message.warning('请输入标题'); return }
  if (newDoc.value.category === 'Project/') {
    newDoc.value.category = 'Project/' + newDoc.value.title.trim()
  }
  await createPersonalDoc(newDoc.value)
  showCreate.value = false
  newDoc.value = { title: '', category: 'Crucible/原矿', contentMd: '' }
  message.success('笔记已创建')
  loadDocs()
  loadCategoryCounts()
}

async function deleteDoc(item) {
  const confirmed = confirm(`确定删除「${item.title || '无标题'}」？`)
  if (!confirmed) return
  try {
    await deletePersonalDoc(item.id)
    docs.value = docs.value.filter(d => d.id !== item.id)
    message.success('已删除')
    loadCategoryCounts()
  } catch (e) {
    message.error('删除失败: ' + (e.response?.data?.message || e.message))
  }
}

function openDoc(id) { router.push(`/kb/personal/${id}`) }

function toggleSelect(id) {
  if (selectedIds.has(id)) selectedIds.delete(id)
  else selectedIds.add(id)
}

async function batchDelete() {
  if (selectedIds.size === 0) return
  const confirmed = confirm(`确定删除选中的 ${selectedIds.size} 篇笔记？此操作不可撤销。`)
  if (!confirmed) return
  batchDeleting.value = true
  let ok = 0, fail = 0
  for (const id of [...selectedIds]) {
    try { await deletePersonalDoc(id); selectedIds.delete(id); ok++ }
    catch { fail++ }
  }
  batchDeleting.value = false
  if (fail > 0) message.warning(`已删除 ${ok} 篇，${fail} 篇删除失败`)
  else message.success(`已删除 ${ok} 篇笔记`)
  selectionMode.value = false
  selectedIds.clear()
  loadDocs()
  loadCategoryCounts()
}

onMounted(() => { loadDocs(); loadCategoryCounts() })

watch(() => route.path, (path) => {
  if (path === '/kb/personal') { loadDocs(); loadCategoryCounts() }
})
</script>

<style scoped>
.kb-page { max-width: var(--content-max-width); margin: 0 auto; }

.kb-header {
  display: flex; align-items: center; justify-content: space-between;
  margin-bottom: var(--space-md); flex-wrap: wrap; gap: var(--space-sm);
}
.kb-header-left { display: flex; align-items: center; gap: var(--space-lg); }
.kb-title { font-size: var(--text-xl); font-weight: 600; color: var(--text-primary); margin: 0; }
.kb-header-right { display: flex; align-items: center; gap: var(--space-xs); }

.kb-search {
  display: flex; align-items: center; gap: var(--space-xs);
  background: var(--bg-card); border: 1px solid var(--border-color);
  border-radius: var(--border-radius-sm); padding: 3px 10px; width: 220px;
}
.kb-search:focus-within { border-color: var(--primary); box-shadow: 0 0 0 3px rgba(79,70,229,0.08); }
.search-input { flex: 1; border: none; outline: none; font-size: var(--text-sm); color: var(--text-primary); background: transparent; }
.search-input::placeholder { color: var(--text-muted); }
.search-hint { font-size: 10px; color: var(--text-muted); background: var(--bg-muted); padding: 1px 5px; border-radius: 3px; }

.sort-select { display: flex; align-items: center; gap: 4px; }
.sort-label { font-size: var(--text-xs); color: var(--text-muted); }
.sort-dropdown {
  font-size: var(--text-xs); color: var(--text-secondary); border: 1px solid var(--border-color);
  border-radius: var(--border-radius-sm); padding: 2px 8px; background: var(--bg-card); cursor: pointer; outline: none;
}

/* 分类栏 */
.category-bar {
  display: flex; gap: var(--space-xs); margin-bottom: var(--space-md); flex-wrap: wrap;
}
.cat-chip {
  display: flex; align-items: center; gap: 3px;
  padding: 4px 12px; font-size: var(--text-xs); font-weight: 500;
  border: 1px solid var(--border-color); border-radius: 16px;
  background: var(--bg-card); color: var(--text-secondary); cursor: pointer;
  transition: var(--transition-fast);
}
.cat-chip:hover { border-color: var(--primary); color: var(--primary); }
.cat-chip.active { background: var(--primary); color: #fff; border-color: var(--primary); }
.cat-icon { font-size: 13px; }
.cat-count { font-size: 10px; opacity: 0.7; margin-left: 2px; }
.meditation-hide-btn {
  display: flex; align-items: center; justify-content: center;
  width: 22px; height: 22px; padding: 0;
  border: 1px solid var(--border-color); border-radius: 50%;
  background: var(--bg-card); color: var(--text-secondary); cursor: pointer;
  transition: var(--transition-fast);
}
.meditation-hide-btn:hover { border-color: var(--primary); color: var(--primary); }

/* 卡片网格 */
.kb-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(320px, 1fr)); gap: var(--space-md); }
.grid-empty {
  grid-column: 1 / -1; display: flex; flex-direction: column;
  align-items: center; padding: var(--space-2xl) 0; color: var(--text-muted); gap: var(--space-sm);
}
.empty-icon { font-size: 40px; }
.empty-text { font-size: var(--text-base); }
.empty-hint { font-size: var(--text-sm); color: var(--text-muted); margin-top: 2px; }

.kb-card {
  position: relative; background: var(--bg-card); border: 1px solid var(--border-color);
  border-radius: var(--border-radius-md); cursor: pointer; transition: var(--transition-fast); overflow: hidden;
}
.kb-card:hover { border-color: var(--primary); box-shadow: 0 2px 8px rgba(79,70,229,0.08); }
.kb-card-inner { padding: var(--space-md); }
.kb-card-delete {
  position: absolute; top: 6px; right: 6px; width: 22px; height: 22px;
  border: none; background: rgba(0,0,0,0.04); border-radius: 4px; cursor: pointer;
  font-size: 12px; color: var(--text-muted); opacity: 0; transition: var(--transition-fast);
  z-index: 2; display: flex; align-items: center; justify-content: center;
}
.kb-card-hide {
  position: absolute; top: 6px; right: 30px; width: 22px; height: 22px;
  border: none; background: rgba(0,0,0,0.04); border-radius: 4px; cursor: pointer;
  font-size: 12px; color: var(--text-muted); opacity: 0; transition: var(--transition-fast);
  z-index: 2; display: flex; align-items: center; justify-content: center;
}
.kb-card:hover .kb-card-delete { opacity: 1; }
.kb-card:hover .kb-card-hide { opacity: 1; }
.kb-card-hide:hover { background: var(--primary-bg); color: var(--primary); }
.kb-card-delete:hover { background: var(--color-error-bg); color: var(--color-error); }
.kb-card-title { font-size: var(--text-base); font-weight: 600; color: var(--text-primary); margin-bottom: var(--space-xs); }
.kb-card-desc {
  font-size: var(--text-sm); color: var(--text-secondary); line-height: 1.6;
  display: -webkit-box; -webkit-line-clamp: 3; -webkit-box-orient: vertical; overflow: hidden; margin-bottom: var(--space-sm);
}
.kb-card-footer { display: flex; justify-content: space-between; align-items: flex-end; gap: var(--space-xs); }
.kb-card-tags { display: flex; flex-wrap: wrap; gap: 4px; flex: 1; min-width: 0; }
.kb-tag {
  font-size: var(--text-xs); color: var(--primary); background: var(--primary-bg);
  padding: 2px 8px; border-radius: 10px; font-weight: 500;
}
.kb-tag.cat-badge { font-size: 11px; font-weight: 600; padding: 2px 10px; }
.kb-card-meta { display: flex; flex-direction: column; align-items: flex-end; gap: 2px; flex-shrink: 0; }
.tier-label { display: none; }
.kb-date { font-size: var(--text-xs); color: var(--text-muted); }
.score-badge { font-size: 12px; font-weight: 700; font-variant-numeric: tabular-nums; }
.score-mark { color: #f59e0b; font-size: 10px; margin-left: 1px; }

/* 批量 */
.kb-card-checkbox { position: absolute; top: 8px; left: 8px; z-index: 3; }
.kb-checkbox-box {
  width: 20px; height: 20px; border: 2px solid var(--border-color); border-radius: 4px;
  display: flex; align-items: center; justify-content: center; background: var(--bg-card);
  transition: var(--transition-fast); cursor: pointer;
}
.kb-checkbox-box.checked { background: var(--primary); border-color: var(--primary); }
.kb-card-selected { border-color: var(--primary); box-shadow: 0 0 0 1px var(--primary); }
.kb-batch-bar {
  position: fixed; bottom: 24px; left: 50%; transform: translateX(-50%);
  background: var(--text-primary); color: #fff; display: flex; align-items: center;
  gap: var(--space-sm); padding: 10px 20px; border-radius: 12px;
  box-shadow: 0 4px 20px rgba(0,0,0,0.25); z-index: 100;
}
.batch-count { font-size: var(--text-sm); font-weight: 500; }

.fade-enter-active, .fade-leave-active { transition: opacity 0.2s, transform 0.2s; }
.fade-enter-from, .fade-leave-to { opacity: 0; transform: translateX(-50%) translateY(10px); }

/* 表单下拉 */
.form-select {
  width: 100%; padding: 6px 10px; font-size: var(--text-sm);
  border: 1px solid var(--border-color); border-radius: var(--border-radius-sm);
  background: var(--bg-card); color: var(--text-primary); outline: none;
}
.form-select:focus { border-color: var(--primary); }
</style>
