<template>
  <div class="org-kb-page">
    <div class="page-header">
      <h1 class="page-title">小组知识库</h1>
    </div>

    <a-modal v-model:open="showDetail" :title="selected && selected.title" :footer="null" width="720px">
      <div class="org-detail" v-html="renderMd(selected && selected.contentMd)"></div>
    </a-modal>

    <div class="page-body">
      <div v-if="docs.length === 0" class="empty-state">
        <div class="empty-icon">📄</div>
        <div class="empty-text">暂无小组知识库内容</div>
        <div class="empty-hint">对话中提取到的 ORG 类型知识点会自动入库到这里</div>
      </div>
      <div class="kb-grid">
        <div v-for="item in docs" :key="item.id" class="kb-card" @click="openOrgDoc(item)">
          <div class="kb-card-title">{{ item.title }}</div>
          <div class="kb-card-desc">{{ item.summary || (item.contentMd || '').slice(0, 120) }}</div>
          <div class="kb-card-footer">
            <div class="kb-card-tags">
              <span v-if="item.faqPriority" class="kb-tag priority">⭐ FAQ #{{ item.faqPriority }}</span>
              <span v-for="t in (item.tags || '').split(',').filter(Boolean)" :key="t" class="kb-tag">{{ t.trim() }}</span>
            </div>
            <span class="kb-date">{{ formatDate(item.updatedAt) }}</span>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { listOrgDocs } from '../api/kb'
import { md as markdownIt } from '../utils/md'

const docs = ref([])
const showDetail = ref(false)
const selected = ref(null)

function renderMd(text) { return markdownIt.render(text || '') }

function formatDate(d) {
  if (!d) return ''
  const date = new Date(d)
  return `${date.getFullYear()}/${String(date.getMonth() + 1).padStart(2, '0')}/${String(date.getDate()).padStart(2, '0')}`
}

function openOrgDoc(item) { selected.value = item; showDetail.value = true }

onMounted(async () => {
  try {
    const r = await listOrgDocs()
    docs.value = r.data || []
  } catch (e) {
    console.error('Failed to load org docs', e)
  }
})
</script>

<style scoped>
.org-kb-page {
  max-width: var(--content-max-width);
  margin: 0 auto;
}
.page-header {
  margin-bottom: var(--space-lg);
}
.page-title {
  font-size: var(--text-xl);
  font-weight: 600;
  color: var(--text-primary);
  margin: 0;
}
.page-body {
  background: var(--bg-card);
  border: 1px solid var(--border-color);
  border-radius: var(--border-radius-md);
  padding: var(--space-lg);
}
.empty-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  padding: var(--space-2xl) 0;
  color: var(--text-muted);
  gap: var(--space-sm);
}
.empty-icon { font-size: 40px; }
.empty-text { font-size: var(--text-base); }
.empty-hint { font-size: var(--text-sm); color: var(--text-muted); margin-top: 4px; }
.kb-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(320px, 1fr));
  gap: var(--space-md);
}
.kb-card {
  background: var(--bg-card);
  border: 1px solid var(--border-color);
  border-radius: var(--border-radius-md);
  padding: var(--space-md);
  cursor: pointer;
  transition: var(--transition-fast);
  display: flex;
  flex-direction: column;
}
.kb-card:hover {
  border-color: var(--primary);
  box-shadow: 0 2px 8px rgba(79, 70, 229, 0.08);
}
.kb-card-title {
  font-size: var(--text-base);
  font-weight: 600;
  color: var(--text-primary);
  margin-bottom: var(--space-xs);
}
.kb-card-desc {
  font-size: var(--text-sm);
  color: var(--text-secondary);
  line-height: 1.6;
  flex: 1;
  display: -webkit-box;
  -webkit-line-clamp: 3;
  -webkit-box-orient: vertical;
  overflow: hidden;
  margin-bottom: var(--space-sm);
}
.kb-card-footer {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: var(--space-xs);
}
.kb-card-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
  flex: 1;
  min-width: 0;
}
.kb-tag {
  font-size: var(--text-xs);
  color: var(--primary);
  background: var(--primary-bg);
  padding: 1px 7px;
  border-radius: 10px;
  font-weight: 500;
}
.kb-tag.priority {
  color: var(--color-warning);
  background: var(--color-warning-bg);
}
.kb-date {
  font-size: var(--text-xs);
  color: var(--text-muted);
  flex-shrink: 0;
}
</style>
