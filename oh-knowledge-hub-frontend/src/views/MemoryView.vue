<template>
  <div class="memory-page">
    <h1 class="page-title">记忆</h1>

    <div class="cards-grid">
      <div class="mem-card" v-for="item in cards" :key="item.type">
        <div class="mc-header">
          <span class="mc-icon">{{ item.icon }}</span>
          <span class="mc-title">{{ item.label }}</span>
          <a-button size="small" type="text" @click="toggleEdit(item)" class="mc-edit-btn">
            {{ editing === item.type ? '取消' : '编辑' }}
          </a-button>
        </div>
        <div class="mc-body" v-if="editing !== item.type">
          <div class="mc-content" v-if="item.content && item.content !== '（暂无）'">{{ item.content }}</div>
          <div class="mc-empty" v-else>暂无内容，点击编辑添加</div>
        </div>
        <div class="mc-body edit-mode" v-else>
          <a-textarea v-model:value="editText" :rows="8" class="mc-textarea" />
          <div class="mc-actions">
            <a-button type="primary" size="small" @click="save(item)" :loading="saving">保存</a-button>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { readMemory, updateMemory } from '../api/memory'
import { message } from 'ant-design-vue'

const cards = ref([
  { type: 'today', icon: '📋', label: '今日动态', content: '' },
  { type: 'week', icon: '📆', label: '本周重点', content: '' },
  { type: 'longterm', icon: '🎯', label: '长期关注', content: '' },
  { type: 'facts', icon: '📌', label: '事实', content: '' }
])
const editing = ref(null)
const editText = ref('')
const saving = ref(false)

async function loadAll() {
  for (const c of cards.value) {
    try {
      const r = await readMemory(c.type)
      c.content = r.data.content
    } catch { c.content = '' }
  }
}

function toggleEdit(card) {
  if (editing.value === card.type) {
    editing.value = null
    editText.value = ''
  } else {
    editing.value = card.type
    editText.value = card.content
  }
}

async function save(card) {
  saving.value = true
  try {
    await updateMemory(card.type, editText.value)
    card.content = editText.value
    editing.value = null
    message.success('已保存')
  } catch {
    message.error('保存失败')
  }
  saving.value = false
}

onMounted(loadAll)
</script>

<style scoped>
.memory-page { max-width: 800px; margin: 0 auto; }
.cards-grid { display: flex; flex-direction: column; gap: var(--space-md); }

.mem-card {
  background: var(--bg-card); border: 0.5px solid var(--border);
  border-radius: var(--radius-chat-card); overflow: hidden;
}
.mc-header {
  display: flex; align-items: center; gap: 8px;
  padding: 10px 16px; border-bottom: 0.5px solid var(--border);
}
.mc-icon { font-size: 16px; }
.mc-title { font-weight: 500; font-size: 0.9rem; color: var(--text); flex: 1; }
.mc-edit-btn { color: var(--text-muted); font-size: 0.78rem; }
.mc-body { padding: 14px 16px; }
.mc-content { font-size: 0.85rem; color: var(--text-light); line-height: 1.6; white-space: pre-wrap; }
.mc-empty { font-size: 0.82rem; color: var(--text-muted); font-style: italic; }
.mc-textarea { font-size: 0.85rem; }
.mc-actions { margin-top: 8px; display: flex; justify-content: flex-end; }
</style>
