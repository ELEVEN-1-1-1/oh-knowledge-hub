<template>
  <div class="chat-layout">
    <!-- 左侧会话列表 -->
    <div class="chat-sidebar" :class="{ collapsed: sessionCollapsed }">
      <template v-if="!sessionCollapsed">
        <div class="sidebar-header">
          <span class="sidebar-title">会话</span>
          <div class="sidebar-actions">
            <a-button size="small" type="text" class="extract-btn" @click="extractCurrentSession" :loading="extracting"
              title="提取本段对话" v-if="currentSession">
              <FileTextOutlined style="font-size:14px"/>
            </a-button>
            <a-button size="small" type="text" class="new-btn" @click="newSession">
            <template #icon><PlusOutlined /></template>
          </a-button>
          </div>
        </div>

      <a-input-search v-model:value="searchText" placeholder="搜索消息..."
        size="small" class="sidebar-search" />

      <div class="session-list">
        <template v-for="(group, label) in groupedSessions" :key="label">
          <div v-if="group.length" class="session-group">
            <div class="session-group-label">{{ label }}</div>
            <div v-for="item in group" :key="item.id" class="session-item"
              :class="{ active: item.id === currentSession?.id }"
              @click="selectSession(item)">
              <div class="session-indicator" v-if="item.pinned"></div>
              <span class="session-title-text">{{ item.title || '新对话' }}</span>
              <div class="session-actions">
                <button class="pin-btn" :class="{ pinned: item.pinned }"
                  @click.stop="togglePin(item)" title="置顶">📌</button>
                <button class="del-btn" @click.stop="removeSession(item)" title="删除">✕</button>
              </div>
            </div>
          </div>
        </template>
      </div>

      <a-button shape="circle" class="new-session-btn" @click="newSession" title="新建对话">
        <PlusOutlined />
      </a-button>
      </template>

      <!-- 收束按钮 -->
      <button class="sidebar-toggle" @click="sessionCollapsed = !sessionCollapsed" :title="sessionCollapsed ? '展开会话' : '收起会话'">
        <svg :class="{ rotated: sessionCollapsed }" width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
          <polyline points="15 18 9 12 15 6"/>
        </svg>
      </button>
    </div>

    <!-- 右侧对话区 -->
    <div class="chat-main">
      <ChatPanel v-if="currentSession" ref="chatPanelRef" :session-id="currentSession.id"
                  :streaming="streaming" :loading-messages="loadingMessages"
                  :thinking-steps="thinkingSteps"
                  :messages="filteredMessages" @send="onSend"
                  @cancel="handleCancel" @regenerate="handleRegenerate" />
      <div v-else class="chat-empty">
        <div class="empty-icon">💬</div>
        <div class="empty-text">选择一个会话或创建新对话</div>
      </div>
    </div>
  </div>

  <!-- 提取事实清单弹窗 -->
  <a-modal v-model:open="showExtractDialog" title="提取的事实清单" width="720px"
    @ok="confirmExtraction" okText="确认入库" :confirmLoading="confirming"
    :footer="null">
    <div v-if="extractedItems.length === 0" class="extract-empty">
      <div class="empty-icon">📄</div>
      <div class="empty-text">该对话未提取到可沉淀的知识点</div>
    </div>
    <div v-else class="extract-body">
      <div class="extract-items">
        <div v-for="(item, i) in extractedItems" :key="i" class="extract-item">
          <div class="extract-item-header">
            <div class="extract-item-check">
              <div class="extract-checkbox" :class="{ checked: item.selected }" @click="item.selected = !item.selected">
                <CheckOutlined v-if="item.selected" style="font-size:11px;color:#fff" />
              </div>
            </div>
            <div class="extract-item-info">
              <div class="extract-item-title">{{ item.title }}</div>
              <div class="extract-item-summary">{{ item.summary }}</div>
            </div>
          </div>
          <div class="extract-item-content">{{ item.content?.slice(0, 200) }}{{ item.content?.length > 200 ? '...' : '' }}</div>
        </div>
      </div>
      <div class="extract-footer">
        <div class="extract-selected">已选 {{ selectedCount }} 条</div>
        <div class="extract-targets">
          <a-checkbox v-model:checked="toPersonal">收进个人库</a-checkbox>
          <a-checkbox v-model:checked="toOrg" style="margin-left:16px">也推送到小组库</a-checkbox>
        </div>
        <a-button type="primary" @click="confirmExtraction" :loading="confirming"
          :disabled="selectedCount === 0">确认入库</a-button>
      </div>
    </div>
  </a-modal>
</template>

<script setup>
import { ref, computed, onMounted, onUnmounted, watch } from 'vue'
import { PlusOutlined, CheckOutlined, FileTextOutlined } from '@ant-design/icons-vue'
import request from '../api/request'
import { createSession, getMessages, getSessions, deleteLastRound, deleteSession, updateSessionPin } from '../api/chat'
import ChatPanel from '../components/ChatPanel.vue'
import { Modal, message } from 'ant-design-vue'

const sessions = ref([])
const currentSession = ref(null)
const messages = ref([])
const loading = ref(false)
const chatPanelRef = ref(null)
const sessionCollapsed = ref(false)
const abortController = ref(null)
const streaming = ref(false)
const thinkingSteps = ref([])
const loadingMessages = ref(false)
const searchText = ref('')

// 会话级提取
const showExtractDialog = ref(false)
const extractedItems = ref([])
const extracting = ref(false)
const confirming = ref(false)
const toPersonal = ref(true)
const toOrg = ref(false)
const selectedCount = computed(() => extractedItems.value.filter(i => i.selected).length)

const groupedSessions = computed(() => {
  const sorted = [...sessions.value].sort((a, b) => {
    if (a.pinned && !b.pinned) return -1
    if (!a.pinned && b.pinned) return 1
    return new Date(b.lastActiveAt) - new Date(a.lastActiveAt)
  })
  const today = [], yesterday = [], earlier = []
  const now = new Date()
  sorted.forEach(s => {
    if (!s.lastActiveAt) { earlier.push(s); return }
    const d = new Date(s.lastActiveAt)
    const diff = Math.floor((now - d) / (1000 * 60 * 60 * 24))
    if (diff === 0) today.push(s)
    else if (diff === 1) yesterday.push(s)
    else earlier.push(s)
  })
  const groups = {}
  if (today.length) groups['今天'] = today
  if (yesterday.length) groups['昨天'] = yesterday
  if (earlier.length) groups['更早'] = earlier
  return groups
})

const filteredMessages = computed(() => {
  if (!searchText.value) return messages.value
  const q = searchText.value.toLowerCase()
  return messages.value.filter(m => m.content?.toLowerCase().includes(q))
})

function filterSessions() {}
async function loadSessions() {
  loading.value = true
  try {
    const res = await getSessions()
    sessions.value = (res.data || []).reverse()
  } catch { sessions.value = [] }
  loading.value = false
}

async function newSession() {
  try {
    const res = await createSession({ mode: 'GENERAL' })
    const session = res.data || {}
    session.title = session.title || '新对话'
    session.pinned = session.pinned || false
    session.lastActiveAt = session.lastActiveAt || new Date().toISOString()
    sessions.value.push(session)
    currentSession.value = session
    messages.value = []
  } catch (e) {
    message.error('创建会话失败: ' + (e.response?.data?.message || e.message))
  }
}

async function selectSession(s) {
  if (!s || !s.id) return
  abortStream()
  currentSession.value = s
  loadingMessages.value = true
  try {
    const res = await getMessages(s.id)
    messages.value = res.data || []
  } catch { messages.value = [] }
  loadingMessages.value = false
}

async function togglePin(item) {
  const newVal = !item.pinned
  try {
    await updateSessionPin(item.id, newVal)
    item.pinned = newVal
  } catch { /* 网络失败不回滚 */ }
}

// ===== 会话级提取 =====

async function extractCurrentSession() {
  const sid = currentSession.value?.id
  if (!sid) return
  extracting.value = true
  try {
    const resp = await request.post(`/kb/curate/session/${sid}`)
    const items = ((resp.data || {}).items || []).map(d => ({ ...d, selected: true }))
    extractedItems.value = items
    showExtractDialog.value = true
    toPersonal.value = true
    toOrg.value = false
    if (items.length === 0) {
      message.info('该对话未提取到可沉淀的知识点')
    }
  } catch (e) {
    message.error('提取失败: ' + (e.response?.data?.message || e.message))
  } finally {
    extracting.value = false
  }
}

async function confirmExtraction() {
  const selected = extractedItems.value.filter(i => i.selected)
  if (selected.length === 0) { message.warning('请至少选择一条事实'); return }
  if (!toPersonal.value && !toOrg.value) { message.warning('请选择去向（个人库/小组库）'); return }
  confirming.value = true
  try {
    const sid = currentSession.value?.id
    const payload = {
      items: selected.map(i => ({
        title: i.title, content: i.content, summary: i.summary, tags: i.tags
      })),
      toPersonal: toPersonal.value,
      toOrg: toOrg.value,
      sessionId: sid
    }
    const resp = await request.post('/kb/curate/confirm', payload)
    const d = resp.data || {}
    const parts = []
    if (d.personal > 0) parts.push(`${d.personal} 条入个人库`)
    if (d.org > 0) parts.push(`${d.org} 条入小组库`)
    message.success(`入库完成：${parts.join('，')}`)
    showExtractDialog.value = false
  } catch (e) {
    message.error('入库失败: ' + (e.response?.data?.message || e.message))
  } finally {
    confirming.value = false
  }
}

async function removeSession(item) {
  Modal.confirm({
    title: '删除会话',
    content: `确定删除「${item.title || '新对话'}」？`,
    okText: '删除', okType: 'danger', cancelText: '取消',
    onOk: async () => {
      await deleteSession(item.id)
      sessions.value = sessions.value.filter(s => s.id !== item.id)
      if (currentSession.value?.id === item.id) {
        currentSession.value = null; messages.value = []
      }
    }
  })
}

function abortStream() {
  if (abortController.value) {
    abortController.value.abort()
  }
}

function abortCurrentRound() {
  abortStream()
  const sessionId = currentSession.value?.id
  if (sessionId) {
    deleteLastRound(sessionId).catch(() => {})
  }
  for (let i = messages.value.length - 1; i >= 0; i--) {
    if (messages.value[i].role === 'USER') { messages.value.splice(i); break }
  }
}

const handleCancel = abortCurrentRound

function handleRegenerate(msgId) {
  const idx = messages.value.findIndex(m => m.id === msgId)
  if (idx < 0) return
  const aiMsg = messages.value[idx]
  // 找前一条用户消息
  let userIdx = idx - 1
  while (userIdx >= 0 && messages.value[userIdx].role !== 'USER') userIdx--
  if (userIdx < 0) return
  const userMsg = messages.value[userIdx]
  // 标记旧消息为已重新生成
  chatPanelRef.value?.markRegenerated(msgId)
  // 删除旧 AI 消息并重发
  messages.value.splice(idx, 1)
  onSend(userMsg.content, userMsg.imageUrls)
}

async function onSend(payload, onDone) {
  const content = typeof payload === 'string' ? payload : payload.content
  const imageUrls = typeof payload === 'string' ? null : payload.imageUrls
  if (!currentSession.value) { onDone?.(); return }
  const sessionId = currentSession.value.id
  // 中断前一轮（如果有）
  if (abortController.value) {
    abortStream()
    deleteLastRound(sessionId).catch(() => {})
    for (let i = messages.value.length - 1; i >= 0; i--) {
      if (messages.value[i].role === 'USER') { messages.value.splice(i); break }
    }
  }
  // 合并 user 消息 + AI 空气泡，一次 push 避免多波渲染
  messages.value.push({ role: 'USER', content, imageUrls }, { role: 'ASSISTANT', content: '' })
  const myController = new AbortController()
  abortController.value = myController
  streaming.value = true
  try {
    const token = localStorage.getItem('token')
    const resp = await fetch(`/api/v1/ai/sessions/${sessionId}/messages`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        'Authorization': 'Bearer ' + token
      },
      signal: myController.signal,
      body: JSON.stringify({ content, imageUrls: imageUrls || undefined })
    })
    if (!resp.ok) {
      // 清理空气泡
      messages.value.pop()
      if (resp.status === 401) {
        message.error('登录已过期，请重新登录')
        localStorage.removeItem('token')
        window.location.hash = '#/login'
        return
      }
      message.error('请求失败: ' + resp.status)
      return
    }
    const reader = resp.body.getReader()
    const decoder = new TextDecoder()
    const lastMsg = messages.value[messages.value.length - 1]
    thinkingSteps.value = []
    let buffer = ''
    let currentEvent = ''
    const timeout = setTimeout(() => { myController.abort() }, 120000)
    let doneReceived = false
    try {
      while (true) {
        const { done, value } = await reader.read()
        if (done) break
        const text = decoder.decode(value, { stream: true })
        buffer += text
        const lines = buffer.split('\n')
        buffer = lines.pop() || ''
        for (const line of lines) {
          if (line.startsWith('event: ')) {
            currentEvent = line.slice(7).trim()
            continue
          }
          if (line.startsWith('data:')) {
            const data = line.slice(5).trim()
            if (currentEvent === 'thought') {
              try { thinkingSteps.value.push(JSON.parse(data)) } catch {}
            } else if (currentEvent === 'reasoning') {
              // 模型原生思考链 → 追加到思考链最后一步的文本中
              if (thinkingSteps.value.length > 0) {
                const last = thinkingSteps.value[thinkingSteps.value.length - 1]
                if (last.icon === '🧠') {
                  last.text += data
                } else {
                  thinkingSteps.value.push({ icon: '🧠', text: data })
                }
              } else {
                thinkingSteps.value.push({ icon: '🧠', text: data })
              }
            } else if (currentEvent === 'tool_call') {
              // thought 已经包含工具信息，这里不需要额外处理
            } else if (currentEvent === 'thinking_end') {
              try {
                const info = JSON.parse(data)
                thinkingSteps.value.push({ icon: '📊', text: '共 ' + info.steps + ' 步 · 耗时 ' + info.duration })
              } catch {}
            } else {
              // token / 默认事件
              if (data === '[DONE]') { doneReceived = true; break }
              if (data === '') continue
              lastMsg.content += data
            }
          }
        }
        if (doneReceived) break
      }
    } finally {
      clearTimeout(timeout)
    }
  } catch (e) {
    if (e.name === 'AbortError') return
    // 清理空气泡 + 错误消息
    if (messages.value.length && messages.value[messages.value.length - 1]?.role === 'ASSISTANT' && !messages.value[messages.value.length - 1]?.content) {
      messages.value.pop()
    }
    message.error('请求异常: ' + e.message)
  } finally {
    // 竞态保护：只有当前 controller 才清空
    if (abortController.value === myController) {
      abortController.value = null
    }
    streaming.value = false
    onDone?.()
    loadSessions()
  }
}

onMounted(loadSessions)
onUnmounted(() => {
  abortStream()
})
</script>

<style scoped>
.chat-layout {
  display: flex;
  gap: 0;
  height: calc(100vh - 48px - 48px);
  margin: calc(-1 * var(--space-lg));
  overflow: hidden;
}

/* ===== 左侧会话列表 ===== */
.chat-sidebar {
  width: 220px;
  flex-shrink: 0;
  display: flex;
  flex-direction: column;
  background: var(--bg-card);
  border-right: 1px solid var(--border-color);
  padding: var(--space-sm) 0;
  position: relative;
  overflow: hidden;
  transition: width 200ms ease;
}
.chat-sidebar.collapsed {
  width: 40px;
  padding: var(--space-sm) 0;
}

.sidebar-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 var(--space-md) var(--space-xs);
}
.sidebar-title {
  font-size: var(--text-sm);
  font-weight: 600;
  color: var(--text-muted);
  text-transform: uppercase;
  letter-spacing: 0.5px;
}
.new-btn { font-size: 15px; }
.sidebar-actions { display: flex; align-items: center; gap: 2px; }
.extract-btn { font-size: 14px; color: var(--text-muted); }
.extract-btn:hover { color: var(--primary); }

.sidebar-search {
  padding: 0 var(--space-md) var(--space-sm);
}

.session-list {
  flex: 1;
  overflow-y: auto;
  padding: 0 var(--space-xs);
}

.session-group {
  margin-bottom: var(--space-xs);
}

.session-group-label {
  font-size: var(--text-xs);
  color: var(--text-muted);
  padding: var(--space-xs) var(--space-md) var(--space-xxs);
  font-weight: 500;
}

.session-item {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 7px var(--space-sm);
  margin: 1px 0;
  border-radius: var(--border-radius-sm);
  cursor: pointer;
  transition: var(--transition-fast);
  position: relative;
}
.session-item:hover { background: var(--bg-hover); }
.session-item.active {
  background: var(--primary-bg);
}
.session-item.active::before {
  content: '';
  position: absolute;
  left: 0;
  top: 6px;
  bottom: 6px;
  width: 3px;
  background: var(--primary);
  border-radius: 2px;
}

.session-indicator {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--primary);
  flex-shrink: 0;
}

.session-title-text {
  flex: 1;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: var(--text-sm);
  color: var(--text-primary);
  line-height: 1.4;
}

.session-actions {
  display: flex;
  gap: 2px;
  opacity: 0;
  transition: var(--transition-fast);
}
.session-item:hover .session-actions { opacity: 1; }

.pin-btn, .del-btn {
  background: none;
  border: none;
  cursor: pointer;
  padding: 2px 4px;
  font-size: 12px;
  color: var(--text-muted);
  border-radius: 4px;
  transition: var(--transition-fast);
  line-height: 1;
}
.pin-btn:hover, .del-btn:hover {
  background: var(--bg-hover);
}
.pin-btn.pinned {
  opacity: 1;
  color: var(--primary);
}
.del-btn:hover { color: var(--color-error); }

/* 底部新建按钮 — FAB 浮动 */
.new-session-btn {
  position: absolute;
  bottom: var(--space-md);
  right: var(--space-md);
  width: 36px;
  height: 36px;
  border-radius: 50% !important;
  padding: 0 !important;
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: 0 2px 8px rgba(0,0,0,0.08);
}

/* 收束按钮 */
.sidebar-toggle {
  position: absolute;
  right: 0;
  top: 50%;
  transform: translateY(-50%);
  width: 18px;
  height: 28px;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--bg-card);
  border: var(--border-width) solid var(--border-color);
  border-right: none;
  border-radius: 3px 0 0 3px;
  cursor: pointer;
  color: var(--text-muted);
  z-index: 2;
  transition: var(--transition-fast);
  padding: 0;
}
.sidebar-toggle:hover {
  color: var(--primary);
  background: var(--primary-bg);
}
.sidebar-toggle svg {
  transition: transform 200ms ease;
}
.sidebar-toggle svg.rotated {
  transform: rotate(180deg);
}
.chat-sidebar.collapsed .sidebar-toggle {
  left: 50%;
  right: auto;
  transform: translate(-50%, -50%);
  border: var(--border-width) solid var(--border-color);
  border-radius: 3px;
  width: 24px;
  height: 32px;
}
.chat-sidebar.collapsed .sidebar-toggle svg {
  transform: rotate(180deg);
}

/* ===== 右侧对话区 ===== */
.chat-main {
  flex: 1;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.chat-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  height: 100%;
  gap: var(--space-md);
  color: var(--text-muted);
}
.empty-icon { font-size: 48px; }
.empty-text { font-size: var(--text-base); }
/* 会话级提取弹窗 */
.extract-body { max-height: 60vh; display: flex; flex-direction: column; }
.extract-items { flex: 1; overflow-y: auto; display: flex; flex-direction: column; gap: 8px; margin-bottom: 16px; }
.extract-item {
  border: 1px solid var(--border-color); border-radius: var(--border-radius-sm); padding: 12px;
  transition: var(--transition-fast);
}
.extract-item:hover { border-color: var(--primary); }
.extract-item-header { display: flex; align-items: flex-start; gap: 10px; margin-bottom: 6px; }
.extract-item-check { flex-shrink: 0; padding-top: 2px; }
.extract-checkbox {
  width: 18px; height: 18px; border: 2px solid var(--border-color); border-radius: 3px;
  display: flex; align-items: center; justify-content: center; cursor: pointer;
  transition: var(--transition-fast);
}
.extract-checkbox.checked { background: var(--primary); border-color: var(--primary); }
.extract-item-info { flex: 1; min-width: 0; }
.extract-item-title { font-size: var(--text-sm); font-weight: 600; color: var(--text-primary); }
.extract-item-summary { font-size: var(--text-xs); color: var(--text-secondary); margin-top: 2px; }
.extract-item-content { font-size: var(--text-xs); color: var(--text-muted); line-height: 1.5; padding-left: 28px; }
.extract-footer {
  display: flex; align-items: center; justify-content: space-between;
  padding-top: 12px; border-top: 1px solid var(--border-color);
}
.extract-selected { font-size: var(--text-sm); color: var(--text-secondary); font-weight: 500; }
.extract-targets { flex: 1; text-align: center; }
.extract-empty { padding: 40px 0; text-align: center; color: var(--text-muted); }

</style>
