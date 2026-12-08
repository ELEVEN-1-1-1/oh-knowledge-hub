<template>
  <div class="changelog-page">
    <div class="page-header">
      <h1 class="page-title">迭代日志</h1>
      <a-button type="primary" @click="showForm = true">
        <template #icon><PlusOutlined /></template>
        记录改动
      </a-button>
    </div>

    <div class="page-body">
      <!-- 新增记录弹窗 -->
      <a-modal v-model:open="showForm" title="记录改动" @ok="submit" okText="保存" width="560px">
        <a-form layout="vertical">
          <a-form-item label="类型">
            <a-select v-model:value="form.type">
              <a-select-option value="fix">🐛 修复</a-select-option>
              <a-select-option value="feat">✨ 新功能</a-select-option>
              <a-select-option value="refactor">🔧 重构</a-select-option>
              <a-select-option value="deploy">🚀 部署</a-select-option>
            </a-select>
          </a-form-item>
          <a-form-item label="标题">
            <a-input v-model:value="form.title" placeholder="简短描述" />
          </a-form-item>
          <a-form-item label="详细说明">
            <a-textarea v-model:value="form.description" :rows="3" placeholder="可选" />
          </a-form-item>
          <a-form-item label="改动的文件">
            <a-textarea v-model:value="form.filesChanged" :rows="2" placeholder="用逗号分隔，可选" />
          </a-form-item>
        </a-form>
      </a-modal>

      <!-- 日志列表 -->
      <div v-if="list.length === 0" class="empty-state">
        <div class="empty-icon">📋</div>
        <div class="empty-text">暂无迭代记录</div>
      </div>

      <div class="log-list">
        <div v-for="item in list" :key="item.id" class="log-item">
          <div class="log-dot" :style="{ background: dotColor(item.type) }"></div>
          <div class="log-card">
            <div class="log-card-header">
              <span class="log-type" :style="{ color: dotColor(item.type) }">
                {{ typeIcon(item.type) }} {{ typeLabel(item.type) }}
              </span>
              <span class="log-date">{{ formatDate(item.deployedAt) }}</span>
            </div>
            <div class="log-title">{{ item.title }}</div>
            <p v-if="item.description" class="log-desc">{{ item.description }}</p>
            <div class="log-footer">
              <span v-if="item.filesChanged" class="log-files">{{ item.filesChanged }}</span>
              <div class="log-actions">
                <button class="log-btn" @click="doView(item)">详情</button>
                <button class="log-btn danger" @click="doDelete(item.id)">删除</button>
              </div>
            </div>
          </div>
        </div>
      </div>
    </div>

    <!-- 详情弹窗 -->
    <a-modal v-model:open="showDetail" title="改动详情" :footer="null" width="640px">
      <a-descriptions v-if="detailItem" :column="1" bordered size="small">
        <a-descriptions-item label="ID">{{ detailItem.id }}</a-descriptions-item>
        <a-descriptions-item label="类型">
          <span :style="{ color: dotColor(detailItem.type) }">
            {{ typeIcon(detailItem.type) }} {{ typeLabel(detailItem.type) }}
          </span>
        </a-descriptions-item>
        <a-descriptions-item label="标题">{{ detailItem.title }}</a-descriptions-item>
        <a-descriptions-item label="详细说明">{{ detailItem.description || '无' }}</a-descriptions-item>
        <a-descriptions-item label="改动的文件">{{ detailItem.filesChanged || '无' }}</a-descriptions-item>
        <a-descriptions-item label="提交哈希">
          <a-typography-text copyable code>{{ detailItem.commitHash }}</a-typography-text>
        </a-descriptions-item>
        <a-descriptions-item label="部署时间">{{ detailItem.deployedAt }}</a-descriptions-item>
      </a-descriptions>
    </a-modal>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { PlusOutlined } from '@ant-design/icons-vue'
import { getChangelog, createChangelog, deleteChangelog } from '../api/changelog'
import { message } from 'ant-design-vue'

const list = ref([])
const showForm = ref(false)
const showDetail = ref(false)
const detailItem = ref(null)
const form = ref({ type: 'fix', title: '', description: '', filesChanged: '' })

function dotColor(type) {
  const m = { fix: '#ef4444', feat: '#22c55e', refactor: '#4f46e5', deploy: '#06b6d4' }
  return m[type] || '#64748b'
}
function typeIcon(type) {
  const m = { fix: '🐛', feat: '✨', refactor: '🔧', deploy: '🚀' }
  return m[type] || '📦'
}
function typeLabel(type) {
  const m = { fix: '修复', feat: '新功能', refactor: '重构', deploy: '部署' }
  return m[type] || type
}
function formatDate(d) {
  if (!d) return ''
  return new Date(d).toLocaleDateString('zh-CN', { year: 'numeric', month: '2-digit', day: '2-digit' })
}

async function load() {
  try {
    const res = await getChangelog()
    list.value = res.data || []
  } catch { list.value = [] }
}

async function submit() {
  if (!form.value.title) { message.warning('请输入标题'); return }
  await createChangelog(form.value)
  showForm.value = false
  form.value = { type: 'fix', title: '', description: '', filesChanged: '' }
  message.success('记录已保存')
  load()
}

async function doDelete(id) {
  await deleteChangelog(id)
  message.success('已删除')
  load()
}

function doView(item) {
  detailItem.value = item
  showDetail.value = true
}

onMounted(load)
</script>

<style scoped>
.changelog-page {
  max-width: var(--content-narrow);
  margin: 0 auto;
}
.page-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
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
  border-radius: var(--border-radius-md);
  border: 1px solid var(--border-color);
  padding: var(--space-lg);
}

/* 空状态 */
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

/* 日志列表 */
.log-list {
  display: flex;
  flex-direction: column;
  gap: 0;
}
.log-item {
  display: flex;
  gap: var(--space-md);
  padding: var(--space-md) 0;
  position: relative;
}
.log-item:not(:last-child)::after {
  content: '';
  position: absolute;
  left: 7px;
  top: 32px;
  bottom: 0;
  width: 1px;
  background: var(--border-color);
}
.log-dot {
  width: 14px; height: 14px;
  border-radius: 50%;
  flex-shrink: 0;
  margin-top: 4px;
  border: 2px solid var(--bg-card);
  box-shadow: 0 0 0 1px var(--border-color);
}
.log-card {
  flex: 1;
  min-width: 0;
}
.log-card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: var(--space-xxs);
}
.log-type {
  font-size: var(--text-xs);
  font-weight: 600;
}
.log-date {
  font-size: var(--text-xs);
  color: var(--text-muted);
}
.log-title {
  font-size: var(--text-base);
  font-weight: 600;
  color: var(--text-primary);
  margin-bottom: 4px;
}
.log-desc {
  font-size: var(--text-sm);
  color: var(--text-secondary);
  line-height: 1.5;
  margin: 0 0 var(--space-xs);
}
.log-footer {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.log-files {
  font-size: var(--text-xs);
  color: var(--text-muted);
}
.log-actions {
  display: flex;
  gap: var(--space-xxs);
}
.log-btn {
  background: none;
  border: none;
  cursor: pointer;
  font-size: var(--text-xs);
  color: var(--text-muted);
  padding: 2px 8px;
  border-radius: 4px;
  transition: var(--transition-fast);
}
.log-btn:hover { color: var(--primary); background: var(--primary-bg); }
.log-btn.danger:hover { color: var(--color-error); background: var(--color-error-bg); }
</style>
