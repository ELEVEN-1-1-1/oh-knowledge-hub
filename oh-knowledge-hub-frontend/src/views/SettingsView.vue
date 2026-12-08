<template>
  <div class="settings-page">
    <h1 class="page-title">系统设置</h1>

    <!-- LLM 配置 -->
    <div class="settings-section">
      <div class="section-header">
        <h2 class="section-title">模型配置</h2>
        <div class="section-status">
          <span class="config-badge" :class="status.hasKey ? 'configured' : 'unconfigured'">
            {{ status.hasKey ? '已配置' : '未配置' }}
          </span>
        </div>
      </div>

      <div class="section-body">
        <a-form layout="vertical">
          <a-form-item label="API 类型">
            <a-select v-model:value="form.apiType"
              :options="apiTypeOptions"
              placeholder="选择 API 协议"
              style="width:100%" />
          </a-form-item>

          <a-form-item label="接口地址">
            <a-input v-model:value="form.baseUrl"
              placeholder="https://api.deepseek.com"
              allow-clear @change="onProviderChanged" />
            <div class="form-hint">中转/代理地址填这里，不要尾部斜杠</div>
          </a-form-item>

          <a-form-item>
            <a-button :loading="fetchingModels" :disabled="!form.baseUrl" @click="fetchModels">
              获取模型列表
            </a-button>
            <span v-if="availableModels.length" style="margin-left:8px;color:#888;font-size:13px">
              已获取 {{ availableModels.length }} 个模型
            </span>
          </a-form-item>

          <a-divider style="margin:16px 0" />

          <!-- 基础模型 -->
          <div class="model-slot-block">
            <div class="model-slot with-toggle">
              <div class="model-slot-left">
                <div class="model-slot-label">语言模型</div>
                <div class="model-slot-desc">用于日常对话、推理等文字任务</div>
              </div>
              <a-select v-model:value="form.chatModel" :options="modelOptions"
                placeholder="选择语言模型" show-search allow-clear style="width:220px" />
            </div>
            <div class="model-slot sub">
              <div class="model-slot-desc">语言模型 Key</div>
              <a-input-password v-model:value="form.apiKey"
                :placeholder="status.hasKey ? '已配置，输入新 Key 覆盖' : '粘贴语言模型 API Key'"
                allow-clear style="width:220px" />
            </div>
          </div>

          <!-- 视觉模型 -->
          <div class="model-slot-block">
            <div class="model-slot with-toggle">
              <div class="model-slot-left">
                <div class="model-slot-label">视觉模型</div>
                <div class="model-slot-desc">识别图片内容，用于对话中发图时自动描述</div>
              </div>
              <a-switch v-model:checked="form.visionEnabled" />
              <a-select v-model:value="form.visionModel" :options="visionModelOptions"
                placeholder="支持视觉的模型" show-search allow-clear style="width:220px" />
            </div>
            <div class="model-slot sub" v-if="form.visionEnabled">
              <div class="model-slot-desc">视觉模型 Key</div>
              <a-input-password v-model:value="form.visionApiKey"
                placeholder="输入 Key 后自动获取模型列表"
                allow-clear style="width:220px" @change="onVisionKeyChanged" />
              <div class="key-hint" v-if="visionKeyError">{{ visionKeyError }}</div>
            </div>
          </div>

          <!-- 生图模型 -->
          <div class="model-slot with-toggle">
            <div class="model-slot-left">
              <div class="model-slot-label">生图模型</div>
              <div class="model-slot-desc">根据文字描述生成图片</div>
            </div>
            <a-switch v-model:checked="form.imageGenEnabled" :disabled="!form.imageGenModel" />
            <a-select v-model:value="form.imageGenModel" :options="modelOptions"
              placeholder="选择生图模型" show-search allow-clear style="width:220px" />
          </div>

          <!-- 声音模型 -->
          <div class="model-slot with-toggle">
            <div class="model-slot-left">
              <div class="model-slot-label">声音模型</div>
              <div class="model-slot-desc">文本转语音 / 语音识别</div>
            </div>
            <a-switch v-model:checked="form.voiceEnabled" :disabled="!form.voiceModel" />
            <a-select v-model:value="form.voiceModel" :options="modelOptions"
              placeholder="选择声音模型" show-search allow-clear style="width:220px" />
          </div>

          <!-- 视频模型 -->
          <div class="model-slot with-toggle">
            <div class="model-slot-left">
              <div class="model-slot-label">视频模型</div>
              <div class="model-slot-desc">根据文字/图片生成视频</div>
            </div>
            <a-switch v-model:checked="form.videoEnabled" :disabled="!form.videoModel" />
            <a-select v-model:value="form.videoModel" :options="modelOptions"
              placeholder="选择视频模型" show-search allow-clear style="width:220px" />
          </div>

          <a-divider style="margin:16px 0" />

          <a-form-item>
            <div class="form-actions">
              <a-button type="primary" @click="saveConfig" :loading="saving">保存配置</a-button>
              <a-button @click="testChat" :loading="testing">
                发条消息测试
              </a-button>
            </div>
          </a-form-item>
        </a-form>

        <a-alert v-if="saveMessage" :message="saveMessage" :type="saveType" closable
          @close="saveMessage = ''" style="margin-top: var(--space-md)" />
      </div>
    </div>

    <!-- 启动说明 -->
    <div class="settings-section">
      <div class="section-header">
        <h2 class="section-title">启动说明</h2>
      </div>
      <div class="section-body">
        <p class="section-desc">也可以启动时通过环境变量传参：</p>
        <pre class="code-block"># PowerShell
$env:DEEPSEEK_API_KEY="sk-xxxx"
$env:LLM_PROVIDER="deepseek"
java -jar oh-knowledge-hub.jar --spring.profiles.active=dev</pre>
        <p class="section-note">页面配置重启后保留，环境变量配置在关掉终端后消失。</p>
      </div>
    </div>

    <!-- 健康数据同步 -->
    <div class="settings-section">
      <div class="section-header">
        <h2 class="section-title">健康数据同步</h2>
        <div class="section-status">
          <span class="config-badge" :class="healthStatus.configured ? 'configured' : 'unconfigured'">
            {{ healthStatus.configured ? '已配置' : '未配置' }}
          </span>
        </div>
      </div>

      <div class="section-body">
        <a-form layout="vertical">
          <a-form-item label="Intervals.icu API Key">
            <a-input-password v-model:value="healthForm.intervalsApiKey"
              :placeholder="healthStatus.configured ? '已配置，输入新 Key 覆盖' : '粘贴你的 Intervals.icu API Key'"
              allow-clear />
            <div class="form-hint">在 intervals.icu 设置页生成，用于拉取华为健康数据</div>
          </a-form-item>
          <a-form-item label="同步时间">
            <a-input v-model:value="healthForm.syncCron"
              placeholder="0 0 8,20 * * ?（默认每天 8:00 和 20:00）" disabled />
            <div class="form-hint">当前为固定时间，暂不支持自定义。后续版本开放</div>
          </a-form-item>
          <a-form-item>
            <div class="form-actions">
              <a-button type="primary" @click="saveHealthConfig" :loading="healthSaving">
                保存健康配置
              </a-button>
            </div>
          </a-form-item>
        </a-form>

        <a-alert v-if="healthMessage" :message="healthMessage" :type="healthMessageType" closable
          @close="healthMessage = ''" style="margin-top: var(--space-md)" />
      </div>
    </div>
  </div>
</template>

<script setup>
import { reactive, ref, onMounted, computed } from 'vue'
import { getLlmConfig, updateLlmConfig, getHealthConfig, updateHealthConfig } from '../api/config'
import { deleteSession } from '../api/chat'
import { message } from 'ant-design-vue'

const form = reactive({
  provider: 'openai', apiKey: '', baseUrl: 'https://www.packyapi.com', apiType: 'openai',
  chatModel: '',
  visionModel: '', visionEnabled: false, visionApiKey: '',
  imageGenModel: '', imageGenEnabled: false,
  voiceModel: '', voiceEnabled: false,
  videoModel: '', videoEnabled: false
})
const status = reactive({ provider: '', hasKey: false, chatModel: '', lightModel: '', heavyModel: '', baseUrl: '' })
const availableModels = ref([])
const visionAvailableModels = ref([])
const fetchingModels = ref(false)
const visionKeyError = ref('')
const modelOptions = computed(() => availableModels.value.map(m => ({ value: m, label: m })))
const visionModelOptions = computed(() => visionAvailableModels.value.map(m => ({ value: m, label: m })))

const apiTypeOptions = [
  { value: 'openai', label: 'OpenAI Compatible' },
  { value: 'gemini', label: 'Google Gemini' },
  { value: 'claude', label: 'Anthropic Messages' },
  { value: 'openai_response', label: 'OpenAI Responses' },
  { value: 'codex', label: 'ChatGPT Codex (Plus/Pro)' }
]
const saving = ref(false)
const testing = ref(false)
const saveMessage = ref('')
const saveType = ref('success')

async function loadStatus() {
  try {
    const res = await getLlmConfig()
    const data = res.data
    Object.assign(status, data)
    form.apiType = data.apiType || 'openai'
    form.baseUrl = data.baseUrl || 'https://www.packyapi.com'
    form.chatModel = data.chatModel || ''
    form.visionModel = data.visionModel || ''
    form.visionEnabled = data.visionEnabled || false
    form.visionApiKey = ''   // 安全：不回填明文 key
    form.imageGenModel = data.imageGenModel || ''
    form.imageGenEnabled = data.imageGenEnabled || false
    form.voiceModel = data.voiceModel || ''
    form.voiceEnabled = data.voiceEnabled || false
    form.videoModel = data.videoModel || ''
    form.videoEnabled = data.videoEnabled || false
  } catch {
    saveMessage.value = '获取配置状态失败：后端未运行？'
    saveType.value = 'error'
  }
}

async function saveConfig() {
  saving.value = true
  try {
    await updateLlmConfig({
      apiType: form.apiType,
      apiKey: form.apiKey,
      baseUrl: form.baseUrl || undefined,
      chatModel: form.chatModel || undefined,
      visionModel: form.visionModel || undefined,
      visionEnabled: form.visionEnabled,
      visionApiKey: form.visionApiKey || undefined,
      imageGenModel: form.imageGenModel || undefined,
      imageGenEnabled: form.imageGenEnabled,
      voiceModel: form.voiceModel || undefined,
      voiceEnabled: form.voiceEnabled,
      videoModel: form.videoModel || undefined,
      videoEnabled: form.videoEnabled
    })
    saveMessage.value = '配置已保存，下次登录自动加载'
    saveType.value = 'success'
    await loadStatus()
    form.apiKey = ''
  } catch (e) {
    saveMessage.value = '保存失败: ' + (e.response?.data?.message || e.message)
    saveType.value = 'error'
  }
  saving.value = false
}

function onProviderChanged() {
  availableModels.value = []
}

async function fetchModels() {
  fetchingModels.value = true
  try {
    const resp = await fetch('/api/v1/config/llm/models', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'Authorization': 'Bearer ' + localStorage.getItem('token') },
      body: JSON.stringify({ baseUrl: form.baseUrl, apiKey: form.apiKey })
    })
    if (resp.ok) {
      const data = await resp.json()
      const models = data?.data?.models
      if (models && models.length) {
        availableModels.value = models
        message.success(`获取到 ${models.length} 个模型`)
      } else {
        message.warning(data?.msg || '无模型返回')
      }
    } else {
      message.error('获取模型列表失败')
    }
  } catch (e) {
    message.error('请求失败: ' + e.message)
  }
  fetchingModels.value = false
}

async function onVisionKeyChanged() {
  visionKeyError.value = ''
  const key = form.visionApiKey
  if (!key || !form.baseUrl) return
  try {
    const resp = await fetch('/api/v1/config/llm/models', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'Authorization': 'Bearer ' + localStorage.getItem('token') },
      body: JSON.stringify({ baseUrl: form.baseUrl, apiKey: key })
    })
    if (resp.ok) {
      const data = await resp.json()
      const models = data?.data?.models
      if (models && models.length) {
        visionAvailableModels.value = models
      } else {
        visionKeyError.value = '此 Key 未返回可用模型'
      }
    } else {
      visionKeyError.value = '模型获取失败，请检查 Key 或接口地址'
    }
  } catch (e) {
    visionKeyError.value = '请求失败: ' + (e.message || '网络错误')
  }
}

async function testChat() {
  testing.value = true

  let testSessionId = null
  try {
    const resp = await fetch('/api/v1/ai/sessions', {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        'Authorization': 'Bearer ' + localStorage.getItem('token')
      },
      body: JSON.stringify({ mode: 'GENERAL' })
    })
    if (!resp.ok) throw new Error('创建会话失败 HTTP ' + resp.status)
    const session = await resp.json()
    testSessionId = session.data.id

    const msgResp = await fetch(`/api/v1/ai/sessions/${testSessionId}/messages`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        'Authorization': 'Bearer ' + localStorage.getItem('token')
      },
      body: JSON.stringify({ content: '回复"连接成功"四个字' })
    })
    if (!msgResp.ok) throw new Error('消息发送失败 HTTP ' + msgResp.status)

    const reader = msgResp.body.getReader()
    const decoder = new TextDecoder()
    while (true) {
      const { done, value } = await reader.read()
      if (done) break
    }
    message.success('LLM 连接正常，收到回复')
  } catch (e) {
    message.error('测试失败: ' + (e.message || '请求异常'))
  } finally {
    if (testSessionId) deleteSession(testSessionId).catch(() => {})
    testing.value = false
  }
}

// ==================== 健康数据配置 ====================

const healthForm = reactive({ intervalsApiKey: '', syncCron: '0 0 8,20 * * ?' })
const healthStatus = reactive({ configured: false })
const healthSaving = ref(false)
const healthMessage = ref('')
const healthMessageType = ref('success')

async function loadHealthConfig() {
  try {
    const res = await getHealthConfig()
    const data = res.data
    healthStatus.configured = data.hasIntervalsKey
    healthForm.syncCron = data.syncCron || '0 0 8,20 * * ?'
  } catch { /* 忽略 */ }
}

async function saveHealthConfig() {
  healthSaving.value = true
  try {
    await updateHealthConfig({
      intervalsApiKey: healthForm.intervalsApiKey,
      syncCron: healthForm.syncCron
    })
    healthMessage.value = '健康配置已保存'
    healthMessageType.value = 'success'
    healthStatus.configured = !!healthForm.intervalsApiKey
  } catch (e) {
    healthMessage.value = '保存失败: ' + (e.response?.data?.message || e.message)
    healthMessageType.value = 'error'
  }
  healthSaving.value = false
}

onMounted(() => {
  loadStatus(); loadHealthConfig()
})
</script>

<style scoped>
.settings-page {
  max-width: var(--content-narrow);
  margin: 0 auto;
}
.page-title {
  font-size: var(--text-xl);
  font-weight: 600;
  color: var(--text-primary);
  margin: 0 0 var(--space-lg);
}

.settings-section {
  background: var(--bg-card);
  border: 1px solid var(--border-color);
  border-radius: var(--border-radius-md);
  margin-bottom: var(--space-md);
  overflow: hidden;
}
.section-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: var(--space-md) var(--space-lg);
  border-bottom: 1px solid var(--border-muted);
}
.section-title {
  font-size: var(--text-lg);
  font-weight: 600;
  color: var(--text-primary);
  margin: 0;
}
.config-badge {
  font-size: var(--text-xs);
  font-weight: 600;
  padding: 2px 10px;
  border-radius: 10px;
}
.config-badge.configured {
  color: var(--color-success);
  background: var(--color-success-bg);
}
.config-badge.unconfigured {
  color: var(--text-muted);
  background: var(--bg-muted);
}
.section-body {
  padding: var(--space-lg);
}
.section-desc {
  font-size: var(--text-sm);
  color: var(--text-secondary);
  margin: 0 0 var(--space-md);
}
.section-note {
  font-size: var(--text-xs);
  color: var(--text-muted);
  margin: var(--space-sm) 0 0;
}

.form-hint {
  font-size: var(--text-xs);
  color: var(--text-muted);
  margin-top: 2px;
}
.config-status {
  display: flex;
  gap: var(--space-xs);
  flex-wrap: wrap;
}
.config-chip {
  font-size: var(--text-xs);
  padding: 2px 8px;
  background: var(--bg-muted);
  color: var(--text-secondary);
  border-radius: 6px;
  font-family: var(--font-mono);
}
.config-chip.provider {
  background: var(--primary-bg);
  color: var(--primary);
  font-weight: 600;
}
.config-chip.url {
  font-family: var(--font-mono);
  font-size: 11px;
}
.form-actions {
  display: flex;
  gap: var(--space-sm);
}

/* ===== 模型槽位 ===== */
.model-slot-block {
  border-bottom: 1px solid var(--border-muted);
  padding: 12px 0;
}
.model-slot-block:last-child { border-bottom: none; }
.model-slot.sub {
  padding-left: 12px;
  border-left: 2px solid var(--border);
  margin-top: 8px;
}
.model-slot {
  display: flex;
  align-items: center;
  gap: var(--space-sm);
  padding: 12px 0;
  border-bottom: 1px solid var(--border-muted);
}
.model-slot:last-child { border-bottom: none; }
.model-slot.with-toggle { justify-content: flex-start; }
.model-slot-label {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-primary);
  white-space: nowrap;
}
.model-slot-desc {
  font-size: 11px;
  color: var(--text-muted);
  margin-top: 2px;
}
.model-slot-left {
  flex: 1;
  min-width: 0;
}
.key-hint { font-size: 11px; color: #8B2C1F; margin-top: 4px; }
.code-block {
  background: #1e293b;
  color: #e2e8f0;
  padding: var(--space-md);
  border-radius: var(--border-radius-sm);
  font-size: var(--text-sm);
  line-height: 1.6;
  overflow-x: auto;
  font-family: var(--font-mono);
}
</style>
