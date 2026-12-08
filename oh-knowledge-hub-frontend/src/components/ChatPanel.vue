<template>
  <div class="chat-panel">
    <div class="message-list" ref="msgList">
      <div v-for="(m, _i) in messages" :key="m.id || _i" class="message-row"
           :class="[
             m.role === 'USER' ? 'row-user' : 'row-assistant',
             { regenerated: m.role === 'ASSISTANT' && regeneratedIds.has(m.id) }
           ]">

        <!-- AI 消息 -->
        <template v-if="m.role === 'ASSISTANT'">
          <div class="ai-avatar">
            <svg width="28" height="28" viewBox="0 0 28 28" fill="none"><circle cx="14" cy="14" r="13.5" fill="#F5F0E8" stroke="#b0a89a" stroke-width="1"/><path d="M19 21c0-3.3-2.2-6-5-6s-5 2.7-5 6m5-13c1.9 0 3.5 1.6 3.5 3.5s-1.6 3.5-3.5 3.5-3.5-1.6-3.5-3.5 1.6-3.5 3.5-3.5z" fill="#3a4a5a"/></svg>
          </div>
          <div class="ai-body">
            <div class="ai-header"><span class="ai-name">Chili</span></div>

            <!-- 思考链：显示推理和工具调用过程 -->
            <div v-if="_i === messages.length - 1 && props.thinkingSteps.length && !doneReceived"
                 class="think-chain">
              <div class="think-chain-toggle" @click="expandedChain[_i] = !expandedChain[_i]">
                <svg :class="{ rotated: expandedChain[_i] }" width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
                  <polyline points="15 18 9 12 15 6"/>
                </svg>
                <span>{{ expandedChain[_i] ? '收起' : '思考过程' }}</span>
                <span class="chain-badge">{{ stepsCompleted }} 步</span>
              </div>
              <div v-if="expandedChain[_i]" class="think-chain-steps">
                <div v-for="(s, j) in props.thinkingSteps" :key="j" class="tc-row">
                  <span class="tc-icon" :class="{ ok: s.icon === '✔', fail: s.icon === '✘', info: s.icon === '📊' }">{{ s.icon }}</span>
                  <span class="tc-text">{{ s.text }}</span>
                </div>
              </div>
            </div>

            <div v-if="splitThinking(m.content).thinking" class="thinking-block">
              <div class="thinking-toggle" @click="toggleThinking(_i)">
                <svg :class="{ rotated: expandedThinking[_i] }" width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="15 18 9 12 15 6"/></svg>
                <span>{{ expandedThinking[_i] ? '收起思考' : '思考过程' }}</span>
              </div>
              <div v-if="expandedThinking[_i]" class="thinking-content" v-html="renderMd(splitThinking(m.content).thinking)"></div>
            </div>
            <div class="ai-content" v-html="renderMd(splitThinking(m.content).body)"></div>
            <span v-if="props.streaming && _i === messages.length - 1" class="streaming-cursor">▍</span>
            <div class="msg-meta">
              <span v-if="!props.streaming || _i < messages.length - 1" class="msg-time">{{ formatTime(m.createdAt) }}</span>
              <template v-if="m.role === 'ASSISTANT' && !props.streaming">
                <button class="meta-btn" @click="speakMessage(m)" :disabled="speakingMsgs.has(m.id)">
                  {{ speakingMsgs.has(m.id) ? '合成中...' : '播放' }}
                </button>
                <button class="meta-btn" @click="$emit('regenerate', m.id)">重新生成</button>
                <button class="meta-btn" @click="extractMessage(m)" :disabled="extractingMessages.has(m.id)">
                  {{ extractingMessages.has(m.id) ? '提取中...' : '提取' }}
                </button>
              </template>
            </div>
          </div>
        </template>

        <!-- 用户消息 -->
        <template v-else>
          <div class="user-body">
            <div class="user-header"><span class="user-name">秋水</span></div>
            <div v-if="m.imageUrls" class="user-images">
              <img v-for="(url, ui) in parseJsonArray(m.imageUrls)" :key="ui" :src="url" class="user-image" />
            </div>
            <div v-if="m.content && m.content !== '（图片）'" class="user-bubble" v-html="renderMd(m.content)"></div>
          </div>
        </template>

      </div>
    </div>

    <div class="input-area">
      <!-- 图片缩略图预览 -->
      <div v-if="pendingImages.length" class="image-preview-strip">
        <div v-for="(img, i) in pendingImages" :key="i" class="preview-item">
          <img :src="img.preview" />
          <button class="preview-remove" @click="removeImage(i)">×</button>
        </div>
      </div>
      <div class="input-wrapper">
        <button class="image-pick-btn" @click="pickImage" title="添加图片">
          <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round"><rect x="3" y="3" width="18" height="18" rx="2"/><circle cx="8.5" cy="8.5" r="1.5"/><polyline points="21 15 16 10 5 21"/></svg>
        </button>
        <input type="file" accept="image/*" multiple hidden ref="fileInput" @change="onFilePicked" />
        <a-textarea v-model:value="inputText" :rows="1" :autoSize="{ minRows: 1, maxRows: 6 }"
                    placeholder="发消息..." @pressEnter.prevent="send" :disabled="props.streaming"
                    @paste="onPaste" />
        <button v-if="!props.streaming && !isRecording" class="send-btn mic-btn" @click="startRecording" :disabled="props.streaming" title="语音输入">
          <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><path d="M12 1a3 3 0 0 0-3 3v8a3 3 0 0 0 6 0V4a3 3 0 0 0-3-3z"/><path d="M19 10v2a7 7 0 0 1-14 0v-2"/><line x1="12" y1="19" x2="12" y2="23"/><line x1="8" y1="23" x2="16" y2="23"/></svg>
        </button>
        <button v-if="isRecording" class="send-btn stop-btn" @click="stopRecording" title="停止录音">
          <svg width="12" height="12" viewBox="0 0 24 24" fill="currentColor"><rect x="6" y="6" width="12" height="12" rx="2"/></svg>
        </button>
        <button v-if="!props.streaming && !isRecording" class="send-btn" :disabled="!inputText.trim() && !pendingImages.length" @click="send">
          <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><line x1="12" y1="19" x2="12" y2="5"/><polyline points="5 12 12 5 19 12"/></svg>
        </button>
        <button v-else class="send-btn stop-btn" @click="cancelMessage">
          <svg width="16" height="16" viewBox="0 0 24 24" fill="currentColor"><rect x="6" y="6" width="12" height="12" rx="2"/></svg>
        </button>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, reactive, computed, watch, nextTick } from 'vue'
import { md as markdownIt } from '../utils/md'
import request from '../api/request'
import { message } from 'ant-design-vue'

const props = defineProps({
  sessionId: Number,
  messages: { type: Array, default: () => [] },
  thinkingSteps: { type: Array, default: () => [] },
  streaming: { type: Boolean, default: false },
  loadingMessages: { type: Boolean, default: false }
})
const emit = defineEmits(['send', 'cancel', 'regenerate'])

const regeneratedIds = reactive(new Set())

const inputText = ref('')
const msgList = ref(null)
const extracting = ref(false)
const extractingMessages = ref(new Set())
const speakingMsgs = ref(new Set())
const expandedThinking = reactive({})
const expandedChain = reactive({})
const showChain = ref(true)
const doneReceived = ref(false)

const stepsCompleted = computed(() => {
  return (props.thinkingSteps || []).filter(s => s.icon === '✔').length
})
const pendingImages = ref([])
const fileInput = ref(null)

// 录音
const isRecording = ref(false)
let mediaRecorder = null
let audioChunks = []

function toggleThinking(idx) { expandedThinking[idx] = !expandedThinking[idx] }

function splitThinking(text) {
  if (!text) return { thinking: '', body: '' }
  const m = text.match(/<think(?:ing)?>\s*([\s\S]*?)\s*<\/think(?:ing)?>/i)
  if (m) return { thinking: m[1].trim(), body: text.replace(m[0], '').trim() }
  return { thinking: '', body: text }
}

function formatTime(d) {
  if (!d) return ''
  return new Date(d).toLocaleTimeString('zh-CN', { hour: '2-digit', minute: '2-digit' })
}

function parseJsonArray(str) {
  if (!str) return []
  try { return JSON.parse(str) } catch { return [] }
}

function renderMd(text) {
  if (!text) return ''
  let t = text
  t = t.replace(/(^|[。：;;\n])([\u4e00-\u9fff])-([^\s])/gm, '$1$2- $3')
  t = t.replace(/(^|[。：;;\n])([\u4e00-\u9fff])\*([^\s*])/gm, '$1$2* $3')
  t = t.replace(/(^|[。：;;\n])([\u4e00-\u9fff])(\d+)\.([^\s])/gm, '$1$2$3. $4')
  return markdownIt.render(t)
}

function cancelMessage() { inputText.value = ''; emit('cancel') }

// ===== 图片处理 =====
function pickImage() { fileInput.value?.click() }

function removeImage(i) {
  if (pendingImages.value[i]?.preview) URL.revokeObjectURL(pendingImages.value[i].preview)
  pendingImages.value.splice(i, 1)
}

async function onFilePicked(e) {
  for (const file of e.target.files) await uploadImage(file)
  e.target.value = ''
}

async function onPaste(e) {
  const items = e.clipboardData?.items
  if (!items) return
  for (const item of items) {
    if (item.type.startsWith('image/')) {
      e.preventDefault()
      await uploadImage(item.getAsFile())
    }
  }
}

async function uploadImage(file) {
  if (!file || pendingImages.value.length >= 4) return
  const preview = URL.createObjectURL(file)
  const form = new FormData()
  form.append('file', file)
  try {
    const resp = await request.post('/images/upload', form)
    pendingImages.value.push({ url: resp.data.url, preview })
  } catch (e) {
    URL.revokeObjectURL(preview)
    message.error('图片上传失败')
  }
}

// ===== 录音 =====
async function startRecording() {
  try {
    const stream = await navigator.mediaDevices.getUserMedia({ audio: true })
    audioChunks = []
    mediaRecorder = new MediaRecorder(stream)
    mediaRecorder.ondataavailable = e => audioChunks.push(e.data)
    mediaRecorder.onstop = async () => {
      stream.getTracks().forEach(t => t.stop())
      const blob = new Blob(audioChunks, { type: 'audio/webm' })
      try {
        const form = new FormData()
        form.append('file', blob, 'recording.webm')
        const resp = await request.post('/voice/recognize', form, { headers: { 'Content-Type': 'multipart/form-data' } })
        const text = resp.data?.text || ''
        if (text) {
          inputText.value = text
          await nextTick()
          send()
        } else {
          message.warning('未识别到语音')
        }
      } catch { message.error('语音识别失败') }
    }
    mediaRecorder.start()
    isRecording.value = true
  } catch { message.error('无法访问麦克风') }
}

function stopRecording() {
  if (mediaRecorder) { mediaRecorder.stop(); isRecording.value = false }
}

// ===== 发送 =====

async function extractMessage(msg) {
  if (!msg?.id || extractingMessages.value.has(msg.id)) return
  extractingMessages.value.add(msg.id)
  try {
    const resp = await request.post(`/kb/curate/message/${msg.id}`, {}, { timeout: 120000 })
    const personal = resp.data.personal || 0
    const org = resp.data.org || 0
    if (personal > 0 || org > 0) {
      const parts = []
      if (personal > 0) parts.push(`${personal} 条入个人库`)
      if (org > 0) parts.push(`${org} 条入小组库`)
      message.success(`提取成功：${parts.join('，')}`)
    } else {
      message.warning('该消息未提取到可沉淀的知识点')
    }
  } catch { message.error('提取失败') }
  finally { extractingMessages.value.delete(msg.id) }
}

async function speakMessage(msg) {
  if (!msg?.content || speakingMsgs.value.has(msg.id)) return
  const rawText = (msg.content || '').replace(/<[^>]+>/g, '').replace(/\*\*/g, '').replace(/■/g, '')
  if (!rawText.trim()) return
  speakingMsgs.value.add(msg.id)
  try {
    const resp = await request.post('/voice/synthesize', { text: rawText.substring(0, 500) })
    const url = resp.data?.url
    if (url) {
      const audio = new Audio(url)
      audio.play()
    } else {
      message.warning('语音合成失败')
    }
  } catch { message.error('语音合成失败') }
  finally { speakingMsgs.value.delete(msg.id) }
}

function exportChat() {
  let md = `# ${props.sessionId ? '对话 #' + props.sessionId : '对话导出'}\n\n`
  props.messages.forEach(m => {
    md += `### ${m.role === 'USER' ? '**你**' : '**AI**'}\n\n${m.content}\n\n---\n\n`
  })
  const blob = new Blob([md], { type: 'text/markdown;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url; a.download = `对话-${props.sessionId || Date.now()}.md`
  a.click(); URL.revokeObjectURL(url)
}

async function send() {
  if ((!inputText.value.trim() && !pendingImages.value.length) || props.streaming) return
  const text = inputText.value
  const imageUrls = pendingImages.value.map(i => i.url)
  inputText.value = ''
  pendingImages.value = []
  await nextTick()
  const payload = {
    content: text || '（图片）',
    imageUrls: imageUrls.length ? JSON.stringify(imageUrls) : undefined
  }
  await new Promise((resolve) => { emit('send', payload, resolve) })
}

function scrollBottom() {
  nextTick(() => {
    const el = msgList.value
    if (!el) return
    if (el.scrollHeight - el.scrollTop - el.clientHeight < 120) {
      el.scrollTop = el.scrollHeight
    }
  })
}

function markRegenerated(msgId) {
  regeneratedIds.add(msgId)
}

defineExpose({ markRegenerated })

watch(() => props.messages.length, scrollBottom)
</script>

<style scoped>
.chat-panel { display: flex; flex-direction: column; flex: 1; min-height: 0; background: #F5F0E8; }

.message-list {
  flex: 1; overflow-y: auto;
  padding: 16px 0 12px;
  scroll-behavior: smooth;
  max-width: 680px; margin: 0 auto; width: 100%;
}
.message-row { display: flex; margin-bottom: 28px; }

.row-assistant { flex-direction: row; align-items: flex-start; gap: 10px; }
.row-assistant.regenerated { opacity: 0.4; pointer-events: none; }
.row-assistant.regenerated .meta-btn { pointer-events: auto; opacity: 1; }
.row-user { flex-direction: row-reverse; }

.ai-avatar { width: 28px; height: 28px; flex-shrink: 0; margin-top: 2px; line-height: 0; }
.ai-body { flex: 1; min-width: 0; }
.ai-header { margin-bottom: 4px; }
.ai-name { font-size: 12px; font-weight: 500; color: #999; }
.ai-content { font-size: 15px; line-height: 1.75; color: #2c2c2c; }

.user-body { display: flex; flex-direction: column; align-items: flex-end; max-width: 65%; }
.user-header { margin-bottom: 4px; }
.user-name { font-size: 12px; font-weight: 500; color: #999; }
.user-bubble {
  background: #E8E4DC; color: #2c2c2c;
  padding: 10px 18px; border-radius: 14px;
  font-size: 15px; line-height: 1.7;
}

/* 用户发送的图片 */
.user-images {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-bottom: 4px;
  justify-content: flex-end;
}
.user-image {
  max-width: 200px;
  max-height: 200px;
  border-radius: 8px;
  object-fit: cover;
  border: 1px solid #e0dbd0;
}
.user-bubble :deep(p) { margin: 0; }
.user-bubble :deep(code) { background: rgba(0,0,0,0.08); padding: 2px 5px; border-radius: 3px; font-size: 0.9em; }

.thinking-block { margin-bottom: 12px; border: 1px solid #e8e4dc; border-radius: 6px; overflow: hidden; }
.thinking-toggle {
  display: flex; align-items: center; gap: 6px;
  padding: 6px 12px; font-size: 11px; color: #b0a89a;
  cursor: pointer; user-select: none; background: #f8f5f0;
}
.thinking-toggle svg { transition: transform 0.25s ease; flex-shrink: 0; opacity: 0.6; }
.thinking-toggle svg.rotated { transform: rotate(90deg); }
.thinking-content {
  padding: 12px 16px; font-size: 13px; color: #999;
  line-height: 1.6; border-top: 1px solid #e8e4dc; background: #fdfbf7;
}

.msg-meta { display: flex; align-items: center; gap: 8px; margin-top: 6px; }
.msg-time { font-size: 11px; color: #c0b8a8; }
.meta-btn {
  font-size: 11px; color: #c0b8a8; background: none; border: none;
  cursor: pointer; padding: 2px 4px; border-radius: 3px;
}
.meta-btn:hover { color: #888; }

/* ===== 思考链 ===== */
.think-chain {
  margin-bottom: 10px;
  background: var(--bg);
  border: 0.5px solid var(--border);
  border-radius: var(--radius-chat-card);
  overflow: hidden;
}
.think-chain-toggle {
  display: flex; align-items: center; gap: 6px;
  padding: 5px 12px; cursor: pointer;
  font-size: 0.73rem; color: var(--text-muted);
  user-select: none;
}
.think-chain-toggle:hover { background: rgba(0,0,0,0.02); }
.chain-badge {
  margin-left: auto; font-size: 0.68rem;
  padding: 1px 7px; border-radius: 10px;
  background: var(--accent-light); color: var(--accent);
}
.think-chain-steps { padding: 2px 12px 8px; }
.tc-row { display: flex; align-items: center; gap: 6px; padding: 2px 0; }
.tc-icon { width: 16px; text-align: center; font-size: 11px; flex-shrink: 0; color: var(--text-muted); }
.tc-icon.ok { color: #4A6B4A; }
.tc-icon.fail { color: #8B2C1F; }
.tc-icon.info { color: var(--accent); }
.tc-text { font-size: 0.76rem; color: var(--text-light); line-height: 1.4; }

.streaming-cursor { color: #537d96; font-size: 15px; animation: blink 1s step-end infinite; }
@keyframes blink { 50% { opacity: 0; } }

.ai-content :deep(.md-h2) { margin: 28px 0 8px; font-size: 18px; font-weight: 600; color: #2c2c2c; }
.ai-content :deep(.md-h3) { margin: 22px 0 6px; font-size: 15px; font-weight: 600; color: #2c2c2c; }
.ai-content :deep(.md-h4) { margin: 18px 0 5px; font-size: 14px; font-weight: 600; color: #2c2c2c; }
.ai-content :deep(.md-p) { margin: 0 0 12px; }
.ai-content :deep(.md-p:last-child) { margin-bottom: 0; }
.ai-content :deep(.md-ul), .ai-content :deep(.md-ol) { margin: 8px 0; padding-left: 22px; }
.ai-content :deep(.md-li) { margin-bottom: 3px; }
.ai-content :deep(.md-strong) { font-weight: 600; }
.ai-content :deep(.md-em) { font-style: italic; }
.ai-content :deep(.md-code) {
  background: rgba(0,0,0,0.05); padding: 2px 5px; border-radius: 3px;
  font-size: 0.88em; font-family: 'JetBrains Mono', ui-monospace, monospace;
}
.ai-content :deep(.md-pre) {
  margin: 16px 0; border-radius: 8px; overflow-x: auto;
  background: #f8f6f1; border: 1px solid #e8e4dc; border-left: 3px solid #537d96;
  position: relative;
}
.ai-content :deep(.md-fence) { display: block; padding: 14px 18px; background: transparent; font-size: 13px; line-height: 1.6; }
.ai-content :deep(.md-lang-tag) {
  position: absolute; top: 6px; right: 10px;
  font-size: 11px; line-height: 1; font-family: 'JetBrains Mono', ui-monospace, monospace;
  color: #a89f8d; background: rgba(0,0,0,0.045); padding: 3px 8px; border-radius: 4px;
  user-select: none;
}
.ai-content :deep(.md-blockquote) {
  margin: 14px 0; padding: 8px 16px; border-left: 2.5px solid #d0c8b8; color: #888; font-size: 0.93em;
}
.ai-content :deep(.md-hr) { border: none; border-top: 1px solid #e8e4dc; margin: 24px 0; }
.ai-content :deep(.md-link) { color: #537d96; text-decoration: none; }
.ai-content :deep(.md-link:hover) { text-decoration: underline; }
.ai-content :deep(.md-img) { max-width: 100%; border-radius: 6px; }
.ai-content :deep(.md-table) { width: 100%; border-collapse: collapse; margin: 14px 0; font-size: 14px; }
.ai-content :deep(.md-th) { background: #f8f6f1; padding: 8px 12px; border: 1px solid #e8e4dc; text-align: left; font-weight: 600; }
.ai-content :deep(.md-td) { padding: 6px 12px; border: 1px solid #e8e4dc; }
.ai-content :deep(.md-s) { text-decoration: line-through; color: #999; }

.input-area { padding: 0 0 20px; background: #F5F0E8; max-width: 680px; margin: 0 auto; width: 100%; }

.image-preview-strip { display: flex; gap: 6px; margin-bottom: 8px; flex-wrap: wrap; }
.preview-item { position: relative; width: 56px; height: 56px; }
.preview-item img { width: 100%; height: 100%; object-fit: cover; border-radius: 8px; border: 1px solid #e0dbd0; }
.preview-remove { position: absolute; top: -6px; right: -6px; width: 18px; height: 18px; border-radius: 50%; background: #999; color: #fff; border: none; font-size: 12px; cursor: pointer; line-height: 1; display: flex; align-items: center; justify-content: center; }
.image-pick-btn { flex-shrink: 0; width: 32px; height: 32px; border-radius: 6px; border: 1px solid #e0dbd0; background: none; color: #b0a89a; cursor: pointer; display: flex; align-items: center; justify-content: center; }
.image-pick-btn:hover { color: #537d96; border-color: #b0a89a; }
.input-wrapper {
  display: flex; align-items: flex-end; gap: 8px;
  background: #fff; border-radius: 12px; padding: 10px 8px 10px 18px;
  border: 1px solid #e8e4dc;
}
.input-wrapper:focus-within { border-color: #c0b8a8; box-shadow: 0 0 0 3px rgba(83,125,150,0.08); }
.input-wrapper :deep(.ant-input) {
  flex: 1; border: none !important; background: transparent !important;
  resize: none; font-size: 14px; padding: 4px 0; box-shadow: none !important; color: #2c2c2c;
}
.input-wrapper :deep(.ant-input):focus { box-shadow: none !important; }
.input-wrapper :deep(.ant-input)::placeholder { color: #c0b8a8; }
.send-btn {
  flex-shrink: 0; width: 32px; height: 32px; border-radius: 50%; border: none;
  background: #d0c8b8; color: #fff; cursor: pointer;
  display: flex; align-items: center; justify-content: center;
}
.send-btn:hover:not(:disabled) { background: #537d96; }
.send-btn:disabled { opacity: 0.35; cursor: not-allowed; }
.mic-btn { background: #b0a89a; }
.mic-btn:hover { background: #537d96 !important; }
.stop-btn { background: #b0a89a; }
.stop-btn:hover { background: #d97777 !important; }
</style>
