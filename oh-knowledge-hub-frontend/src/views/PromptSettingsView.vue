<template>
  <div class="prompt-settings">
    <div class="page-top">
      <span class="page-label">助手人格</span>
      <span class="auto-save" v-if="saveStatus">{{ saveStatus }}</span>
    </div>

    <div class="prompt-card">
      <p class="prompt-desc">描述助手是谁、擅长什么。用户名用 <code v-text="'{{userName}}'"></code> 自动替换。</p>
      <textarea
        v-model="prompt"
        :rows="14"
        class="prompt-area"
        placeholder="示例：你是秋水的个人助手，擅长技术架构和文学分析..."
        @input="onChange"
        spellcheck="false"
      />
      <div class="prompt-foot">
        <a-button size="small" type="primary" @click="save" :loading="saving">保存</a-button>
        <a-button size="small" @click="reset" :disabled="!hasCustom">恢复默认</a-button>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, onMounted, watch } from 'vue'
import { useRoute } from 'vue-router'
import request from '@/api/request'

const route = useRoute()
const prompt = ref('')
const saving = ref(false)
const saveStatus = ref('')
const hasCustom = ref(false)
const defaultPrompt = ref('')
const profileName = ref('')
let saveTimer = null
const userId = ref(1)

onMounted(async () => { await loadProfileName(); await loadPrompt() })
watch(() => route.path, async (path) => { if (path === '/settings/prompt') await loadProfileName() })

async function loadPrompt() {
  try {
    const res = await request.get(`/config/prompt?userId=${userId.value}`)
    if (res) {
      let content = res.content || ''
      content = content.replace(/\{\{userName\}\}/g, profileName.value || '用户')
      prompt.value = content
      defaultPrompt.value = res.content || ''
      hasCustom.value = res.isCustom || false
    }
  } catch { /* silent */ }
}

async function loadProfileName() {
  try {
    const res = await request.get(`/config/profile?userId=${userId.value}`)
    if (res && res.name) profileName.value = res.name
  } catch { /* silent */ }
}

function onChange() {
  saveStatus.value = '未保存'
  clearTimeout(saveTimer)
  saveTimer = setTimeout(() => save(), 2000)
}

async function save() {
  saving.value = true
  try {
    let content = prompt.value
    if (profileName.value) content = content.replaceAll(profileName.value, '{{userName}}')
    await request.put(`/config/prompt?userId=${userId.value}`, content, {
      headers: { 'Content-Type': 'text/plain' }
    })
    saveStatus.value = '已保存'
    hasCustom.value = !!prompt.value
  } catch {
    saveStatus.value = '保存失败'
  } finally {
    saving.value = false
  }
}

async function reset() {
  prompt.value = ''
  await save()
  await loadPrompt()
}
</script>

<style scoped>
.prompt-settings { max-width: 600px; margin: 0 auto; }
.page-top { display: flex; align-items: baseline; gap: 12px; margin-bottom: 20px; }
.page-label { font-size: 1rem; font-weight: 500; color: var(--text); }
.auto-save { font-size: 0.75rem; color: var(--text-muted); }

.prompt-card {
  background: var(--bg-card); border: 0.5px solid var(--border);
  border-radius: var(--radius-chat-card); padding: 16px 20px;
}
.prompt-desc { font-size: 0.8rem; color: var(--text-muted); margin: 0 0 10px; line-height: 1.5; }
.prompt-desc code { background: var(--bg); padding: 1px 5px; border-radius: 3px; font-size: 0.78rem; }

.prompt-area {
  width: 100%; border: none; outline: none; resize: vertical;
  background: var(--bg); border-radius: var(--radius-chat-card);
  padding: 12px 14px; font-size: 0.85rem; line-height: 1.65;
  color: var(--text); font-family: inherit;
}
.prompt-area::placeholder { color: var(--text-muted); opacity: 0.6; }
.prompt-area:focus { box-shadow: 0 0 0 1px var(--accent); }

.prompt-foot { display: flex; gap: 8px; margin-top: 10px; }
</style>
