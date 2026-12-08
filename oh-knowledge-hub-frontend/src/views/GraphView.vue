<template>
  <div class="graph-page">
    <!-- 顶部操作栏 -->
    <div class="graph-toolbar">
      <div class="toolbar-left">
        <h2 class="page-title">知识图谱</h2>
        <span class="doc-count">{{ nodes.length }} 个节点 / {{ edges.length }} 条边</span>
      </div>
      <div class="toolbar-right">
        <a-tooltip title="关联模式: 点击源节点, 再点目标节点">
          <a-button size="small" :type="linkMode ? 'primary' : 'default'" @click="toggleLinkMode">
            <template #icon><LinkOutlined /></template>
            手动关联
          </a-button>
        </a-tooltip>
        <a-tooltip title="解析所有文档中的 [[wikilink]]，补全图谱边">
          <a-button size="small" @click="doBackfill" :loading="backfilling">
            <template #icon><HistoryOutlined /></template>
            回填历史文档
          </a-button>
        </a-tooltip>
        <a-button size="small" @click="resetView" :disabled="!graph">
          <template #icon><ReloadOutlined /></template>
          重置视图
        </a-button>
        <a-button size="small" @click="fetchData" :loading="loading">
          <template #icon><SyncOutlined /></template>
          刷新
        </a-button>
      </div>
    </div>

    <!-- 关联模式提示 -->
    <div v-if="linkMode" class="link-mode-bar">
      <span v-if="!linkSource">点击第一个节点选择关联源</span>
      <span v-else>已选源文档: <strong>{{ linkSourceTitle }}</strong> — 点击目标节点完成关联</span>
      <a-button size="small" @click="cancelLinkMode" style="margin-left:auto;flex-shrink:0;">取消</a-button>
    </div>

    <!-- 图例 -->
    <div class="graph-legend">
      <div class="legend-item"><span class="legend-dot dot-published"></span>已发布</div>
      <div class="legend-item"><span class="legend-dot dot-draft"></span>草稿</div>
      <div class="legend-item"><span class="legend-dot dot-draft-low"></span>低可信度</div>
      <div class="legend-divider"></div>
      <div class="legend-item"><span class="legend-line"></span>references</div>
      <div class="legend-item"><span class="legend-line dotted"></span>related_to</div>
    </div>

    <!-- G6 画布 -->
    <div id="graph-container" class="graph-container"></div>

    <!-- 加载中 -->
    <div v-if="loading" class="graph-loading">
      <a-spin tip="加载图谱数据..." />
    </div>

    <!-- 空状态 -->
    <div v-if="!loading && nodes.length === 0" class="graph-empty">
      <a-empty description="暂无图谱数据，请先创建知识文档" />
    </div>

    <!-- 右键菜单 -->
    <div v-if="ctxMenu.show" class="context-menu" :style="{ left: ctxMenu.x + 'px', top: ctxMenu.y + 'px' }">
      <div class="context-menu-item" @click="startLinkFromContext">
        <LinkOutlined />
        手动关联此节点
      </div>
      <div class="context-menu-divider" />
      <div class="context-menu-item" @click="viewNodeDoc">
        查看文档
      </div>
    </div>

    <!-- 关联弹窗 -->
    <a-modal v-model:open="linkDlg.open" title="关联文档" @ok="confirmLink" :confirmLoading="linkDlg.loading">
      <a-form layout="vertical">
        <a-form-item label="源文档">
          <a-input :value="linkDlg.srcTitle" disabled />
        </a-form-item>
        <a-form-item label="目标文档">
          <a-select v-model:value="linkDlg.dstId" placeholder="搜索文档" show-search :filter-option="filterOption" style="width:100%">
            <a-select-option v-for="n in otherNodes" :key="n.id" :value="n.id">{{ n.title }}</a-select-option>
          </a-select>
        </a-form-item>
        <a-form-item label="关系类型">
          <a-select v-model:value="linkDlg.relation" style="width:100%">
            <a-select-option value="references">引用 (references)</a-select-option>
            <a-select-option value="related_to">相关 (related_to)</a-select-option>
            <a-select-option value="part_of">组成部分 (part_of)</a-select-option>
            <a-select-option value="supersedes">替代 (supersedes)</a-select-option>
            <a-select-option value="contradicts">矛盾 (contradicts)</a-select-option>
          </a-select>
        </a-form-item>
      </a-form>
    </a-modal>

    <!-- 边操作浮层 -->
    <div v-if="edgeTip.show" class="edge-tooltip" :style="{ left: edgeTip.x + 'px', top: edgeTip.y + 'px' }">
      <div class="edge-tooltip-header">
        <span class="edge-tooltip-rel">{{ edgeTip.relLabel }}</span>
      </div>
      <div class="edge-tooltip-body">
        <a-button size="small" danger @click="doUnlink(edgeTip.edgeId)">
          <template #icon><DeleteOutlined /></template>
          断开此边
        </a-button>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, onBeforeUnmount } from 'vue'
import { useRouter } from 'vue-router'
import { message, Modal } from 'ant-design-vue'
import { ReloadOutlined, SyncOutlined, LinkOutlined, DeleteOutlined, HistoryOutlined } from '@ant-design/icons-vue'
import { Graph } from '@antv/g6'
import { fetchGraphViz, manualLink, unlinkEdge, triggerBackfill } from '../api/kb'

const router = useRouter()
const graph = ref(null)
const loading = ref(false)
const nodes = ref([])
const edges = ref([])
const rawEdges = ref([])

const backfilling = ref(false)
const linkMode = ref(false)
const linkSource = ref(null)
const linkSourceTitle = ref('')

const ctxMenu = ref({ show: false, x: 0, y: 0, nodeId: null })
const linkDlg = ref({ open: false, srcId: null, srcTitle: '', dstId: null, relation: 'references', loading: false })
const edgeTip = ref({ show: false, x: 0, y: 0, edgeId: null, relLabel: '' })

const REL_LABELS = { references: '引用', related_to: '相关', part_of: '组成部分', supersedes: '替代', contradicts: '矛盾', source_of: '来源', validates: '验证', discussed_in: '讨论于' }

const otherNodes = computed(() => nodes.value.filter(n => n.id !== linkDlg.value.srcId))

function filterOption(input, option) {
  return option.title.toLowerCase().includes(input.toLowerCase())
}


// 颜色映射
const STATUS_COLORS = {
  PUBLISHED: '#22c55e',
  DRAFT: '#eab308',
  DRAFT_LOW: '#9ca3af'
}

const STATUS_STROKE = {
  PUBLISHED: '#16a34a',
  DRAFT: '#ca8a04',
  DRAFT_LOW: '#6b7280'
}

function getNodeColor(status) {
  return STATUS_COLORS[status] || '#9ca3af'
}

function getNodeStroke(status) {
  return STATUS_STROKE[status] || '#6b7280'
}

async function fetchData() {
  loading.value = true
  try {
    const res = await fetchGraphViz()
    const data = res.data
    nodes.value = data.nodes || []
    edges.value = data.edges || []
    rawEdges.value = (data.rawEdges || []).length > 0 ? data.rawEdges : data.edges || []
    renderGraph()
  } catch (e) {
    message.error('加载图谱失败: ' + (e.message || '未知错误'))
  } finally {
    loading.value = false
  }
}

function renderGraph() {
  if (graph.value) { graph.value.destroy(); graph.value = null }
  if (nodes.value.length === 0) return

  const g6Data = {
    nodes: nodes.value.map(n => ({
      id: String(n.id),
      data: {
        label: n.title, status: n.status, trustLevel: n.trustLevel,
        category: n.category, docType: n.docType, edgeCount: n.edgeCount
      }
    })),
    edges: edges.value.map(e => ({
      id: String(e.source) + '-' + String(e.target) + '-' + (e.relation || 'related_to'),
      source: String(e.source), target: String(e.target),
      data: { relation: e.relation, weight: e.weight || 0.5, sourceType: e.sourceType }
    }))
  }

  const container = document.getElementById('graph-container')
  if (!container) return

  const width = container.clientWidth, height = container.clientHeight

  const g = new Graph({
    container, width, height, data: g6Data, autoFit: 'view',
    layout: {
      type: 'd3-force', preventOverlap: true, manyBody: { strength: -120 },
      nodeSpacing: 25, linkDistance: 300, animation: true
    },
    node: {
      style: (model) => {
        const status = model.data.status || 'DRAFT_LOW'
        const edgeCount = model.data.edgeCount || 1
        return {
          size: Math.min(60, Math.max(20, 16 + edgeCount * 4)),
          fill: getNodeColor(status), stroke: getNodeStroke(status), lineWidth: 2,
          labelText: model.data.label, labelPlacement: 'bottom', labelOffsetY: 6,
          labelFontSize: 12, labelFill: '#374151', labelFontWeight: 500,
          labelMaxLines: 2, labelWordWrap: true, labelMaxWidth: 120, cursor: 'pointer'
        }
      },
      state: {
        hover: { fill: '#60a5fa', stroke: '#3b82f6', lineWidth: 3, labelFontWeight: 700 },
        selected: { fill: '#93c5fd', stroke: '#3b82f6', lineWidth: 3, shadowBlur: 10, shadowColor: 'rgba(59,130,246,0.3)' }
      }
    },
    edge: {
      type: 'line',
      style: (model) => {
        const weight = model.data.weight || 0.5
        return {
          stroke: '#d1d5db', lineWidth: Math.max(1, weight * 2), strokeOpacity: 0.7,
          labelText: REL_LABELS[model.data.relation] || model.data.relation,
          labelFontSize: 10, labelFill: '#6b7280', labelBackground: true,
          labelBackgroundFill: '#ffffff', labelBackgroundOpacity: 0.8, labelBackgroundRadius: 4,
          endArrow: true, endArrowSize: 8, cursor: 'pointer'
        }
      },
      state: { hover: { stroke: '#3b82f6', lineWidth: 3, strokeOpacity: 1 } }
    },
    behaviors: [
      'drag-canvas', 'zoom-canvas', 'drag-element',
      { type: 'hover-activate', degree: 1, inactiveState: 'inactive' }
    ]
  })

  // 节点点击: 关联模式或跳转
  g.on('node:click', (event) => {
    hideCtxMenu()
    hideEdgeTip()
    const nodeId = event.target.id
    if (!nodeId) return

    if (linkMode.value) {
      if (!linkSource.value) {
        linkSource.value = nodeId
        const node = nodes.value.find(n => String(n.id) === nodeId)
        linkSourceTitle.value = node ? node.title : ''
      } else if (linkSource.value !== nodeId) {
        showLinkModal(linkSource.value)
        linkDlg.value.dstId = Number(nodeId)
        linkMode.value = false
        linkSource.value = null
        linkSourceTitle.value = ''
        container.style.cursor = ''
      }
    } else {
      router.push('/kb/personal/' + nodeId)
    }
  })

  // 右键菜单
  g.on('node:contextmenu', (event) => {
    hideEdgeTip()
    const nodeId = event.target.id
    const rect = container.getBoundingClientRect()
    ctxMenu.value = { show: true, x: event.clientX - rect.left, y: event.clientY - rect.top, nodeId: nodeId }
  })

  // 边点击 → 断边浮层
  g.on('edge:click', (event) => {
    hideCtxMenu()
    const edgeId = event.edge?.id
    if (!edgeId) return
    const ed = event.edge?.data
    const rect = container.getBoundingClientRect()
    edgeTip.value = {
      show: true, x: event.clientX - rect.left, y: event.clientY - rect.top,
      edgeId: edgeId, relLabel: REL_LABELS[ed?.relation] || ed?.relation || '关联'
    }
  })

  // 空白关闭
  g.on('canvas:click', () => { hideCtxMenu(); hideEdgeTip() })

  // 悬停
  g.on('node:pointerenter', () => { container.style.cursor = linkMode.value ? 'crosshair' : 'pointer' })
  g.on('node:pointerleave', () => { container.style.cursor = linkMode.value ? 'crosshair' : 'default' })

  g.render()
  graph.value = g
}
function resetView() {
  if (graph.value) {
    graph.value.fitView({ padding: 40 })
  }
}

function handleResize() {
  if (graph.value) {
    const container = document.getElementById('graph-container')
    if (container) {
      graph.value.setSize(container.clientWidth, container.clientHeight)
    }
  }
}

// ===== 关联模式 =====
function toggleLinkMode() {
  linkMode.value = !linkMode.value
  if (!linkMode.value) {
    linkSource.value = null; linkSourceTitle.value = ''
    document.getElementById('graph-container').style.cursor = ''
  } else {
    document.getElementById('graph-container').style.cursor = 'crosshair'
  }
}

function cancelLinkMode() {
  linkMode.value = false; linkSource.value = null; linkSourceTitle.value = ''
  document.getElementById('graph-container').style.cursor = ''
}

function startLinkFromContext() {
  const nodeId = ctxMenu.value.nodeId
  const node = nodes.value.find(n => String(n.id) === nodeId)
  if (node) {
    linkSource.value = nodeId; linkSourceTitle.value = node.title
    linkMode.value = true
    document.getElementById('graph-container').style.cursor = 'crosshair'
  }
  hideCtxMenu()
}

// ===== 弹窗关联 =====
function showLinkModal(srcId) {
  const node = nodes.value.find(n => String(n.id) === String(srcId))
  linkDlg.value = { open: true, srcId: srcId, srcTitle: node ? node.title : '', dstId: null, relation: 'references', loading: false }
}

async function confirmLink() {
  const srcIdStr = linkDlg.value.srcId; const dstId = linkDlg.value.dstId
  if (!srcIdStr || !dstId) { message.warning('请选择目标文档'); return }
  linkDlg.value.loading = true
  try {
    await manualLink(srcIdStr, dstId, linkDlg.value.relation)
    message.success('关联创建成功')
    linkDlg.value.open = false; linkMode.value = false; linkSource.value = null; linkSourceTitle.value = ''
    document.getElementById('graph-container').style.cursor = ''
    await fetchData()
  } catch (e) { message.error('关联失败: ' + (e.response?.data?.msg || e.message))
  } finally { linkDlg.value.loading = false }
}

// ===== 断边 =====
function doUnlink(edgeId) {
  Modal.confirm({
    title: '断开关联', content: '确定要断开这条关联边吗？',
    okText: '确认断开', okType: 'danger', cancelText: '取消',
    onOk: async () => {
      try { await unlinkEdge(edgeId); message.success('已断开关联'); edgeTip.value.show = false; await fetchData() }
      catch (e) { message.error('断边失败: ' + (e.response?.data?.msg || e.message)) }
    }
  })
}

// ===== 菜单 helper =====
function hideCtxMenu() { ctxMenu.value.show = false }
function hideEdgeTip() { edgeTip.value.show = false }

function viewNodeDoc() {
  if (ctxMenu.value.nodeId) router.push('/kb/personal/' + ctxMenu.value.nodeId)
  hideCtxMenu()
}


// ===== 回填 =====
async function doBackfill() {
  backfilling.value = true
  try {
    const res = await triggerBackfill()
    const result = res.data || res
    message.success('回填完成: ' + (result.edgesCreated || '?') + ' 条边')
    await fetchData()
  } catch (e) {
    message.error('回填失败: ' + (e.response?.data?.msg || e.message))
  } finally {
    backfilling.value = false
  }
}

document.addEventListener('click', (e) => {
  if (ctxMenu.value.show && !e.target.closest('.context-menu')) hideCtxMenu()
  if (edgeTip.value.show && !e.target.closest('.edge-tooltip')) hideEdgeTip()
})


onMounted(() => {
  fetchData()
  window.addEventListener('resize', handleResize)
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', handleResize)
  if (graph.value) {
    graph.value.destroy()
    graph.value = null
  }
})
</script>

<style scoped>
.graph-page {
  flex: 1;
  display: flex;
  flex-direction: column;
  position: relative;
  background: #f9fafb;
  margin: 0;
}

.graph-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 8px 16px;
  background: #fff;
  border-bottom: 1px solid #e5e7eb;
  z-index: 10;
}

.toolbar-left {
  display: flex;
  align-items: center;
  gap: 12px;
}

.page-title {
  font-size: 16px;
  font-weight: 600;
  color: #111827;
  margin: 0;
}

.doc-count {
  font-size: 13px;
  color: #6b7280;
}

.toolbar-right {
  display: flex;
  gap: 8px;
}

/* 图例 */
.graph-legend {
  position: absolute;
  top: 64px;
  right: 16px;
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 10px 14px;
  background: rgba(255,255,255,0.95);
  border: 1px solid #e5e7eb;
  border-radius: 8px;
  font-size: 12px;
  color: #374151;
  z-index: 20;
  box-shadow: 0 2px 8px rgba(0,0,0,0.06);
}

.legend-item {
  display: flex;
  align-items: center;
  gap: 6px;
}

.legend-dot {
  width: 10px;
  height: 10px;
  border-radius: 50%;
  border: 1.5px solid transparent;
}

.dot-published {
  background: #22c55e;
  border-color: #16a34a;
}

.dot-draft {
  background: #eab308;
  border-color: #ca8a04;
}

.dot-draft-low {
  background: #9ca3af;
  border-color: #6b7280;
}

.legend-divider {
  height: 1px;
  background: #e5e7eb;
  margin: 2px 0;
}

.legend-line {
  display: block;
  width: 20px;
  height: 2px;
  background: #d1d5db;
  border-radius: 1px;
}

.legend-line.dotted {
  border-top: 2px dashed #d1d5db;
  background: transparent;
}


/* 关联模式提示条 */
.link-mode-bar {
  display: flex; align-items: center; gap: 8px;
  padding: 6px 16px; background: #eff6ff; border-bottom: 1px solid #bfdbfe;
  font-size: 13px; color: #1e40af; z-index: 10;
}

/* 右键菜单 */
.context-menu {
  position: absolute; z-index: 1000;
  background: #fff; border: 1px solid #e5e7eb; border-radius: 8px;
  box-shadow: 0 4px 16px rgba(0,0,0,0.12); padding: 4px 0; min-width: 160px;
}
.context-menu-item {
  display: flex; align-items: center; gap: 8px;
  padding: 8px 16px; font-size: 13px; color: #374151; cursor: pointer;
}
.context-menu-item:hover { background: #f3f4f6; color: #3b82f6; }
.context-menu-divider { height: 1px; background: #e5e7eb; margin: 4px 0; }

/* 边操作浮层 */
.edge-tooltip {
  position: absolute; z-index: 1000;
  background: #fff; border: 1px solid #e5e7eb; border-radius: 8px;
  box-shadow: 0 4px 16px rgba(0,0,0,0.12); padding: 10px 14px; min-width: 140px;
}
.edge-tooltip-header { margin-bottom: 8px; }
.edge-tooltip-rel { font-size: 12px; font-weight: 600; color: #6b7280; }
.edge-tooltip-body { display: flex; gap: 6px; }

/* 画布 */
.graph-container {
  flex: 1;
  min-height: 0;
  padding: 0;
}

/* 加载中 */
.graph-loading {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  background: rgba(249,250,251,0.8);
  z-index: 30;
}

/* 空状态 */
.graph-empty {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  z-index: 30;
}
</style>
