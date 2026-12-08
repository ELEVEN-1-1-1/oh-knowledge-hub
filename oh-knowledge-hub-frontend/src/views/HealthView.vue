<template>
  <div class="health-page">
    <h1 class="page-title">健康状况</h1>

    <!-- 操作栏 -->
    <div class="action-row">
      <div class="baseline-row" v-if="baselineHr || baselineSleep">
        <div class="baseline-card">
          <span class="baseline-label">静息心率基线</span>
          <span class="baseline-value">{{ baselineHr ?? '—' }} <small>bpm</small></span>
        </div>
        <div class="baseline-card">
          <span class="baseline-label">睡眠评分基线</span>
          <span class="baseline-value">{{ baselineSleep ?? '—' }}</span>
        </div>
        <div class="baseline-card">
          <span class="baseline-label">数据天数</span>
          <span class="baseline-value">{{ recordCount }}</span>
        </div>
      </div>
      <div class="import-actions">
        <a-upload
          :show-upload-list="false"
          :before-upload="handleJsonUpload"
          accept=".json"
        >
          <a-button :loading="importing">
            <UploadOutlined /> 导入华为 JSON
          </a-button>
        </a-upload>
        <a-button @click="syncIntervalsNow" :loading="syncing">
          <SyncOutlined /> 同步 Intervals
        </a-button>
      </div>
    </div>

    <!-- 最新日卡片 -->
    <div class="latest-card" v-if="latest">
      <div class="latest-header">
        <span class="latest-date">{{ latest.date }}</span>
        <a-tag v-if="latest.cardGenerated" color="green">卡片已生成</a-tag>
        <a-tag v-else color="default">待生成</a-tag>
      </div>
      <div class="latest-body">
        <div class="metric-group">
          <div class="metric">
            <span class="metric-label">静息心率</span>
            <span class="metric-value" :class="hrClass(latest.restingHr)">
              {{ latest.restingHr ?? '—' }} <small>bpm</small>
            </span>
          </div>
          <div class="metric">
            <span class="metric-label">睡眠时长</span>
            <span class="metric-value">
              {{ latest.sleepSecs ? fmtDuration(latest.sleepSecs) : '—' }}
            </span>
          </div>
          <div class="metric">
            <span class="metric-label">睡眠评分</span>
            <span class="metric-value" :class="sleepScoreClass(latest.sleepScore)">
              {{ latest.sleepScore ?? '—' }}
            </span>
          </div>
          <div class="metric">
            <span class="metric-label">睡眠质量</span>
            <span class="metric-value">{{ qualityLabel(latest.sleepQuality) }}</span>
          </div>
          <div class="metric">
            <span class="metric-label">步数</span>
            <span class="metric-value">{{ latest.steps?.toLocaleString() ?? '—' }}</span>
          </div>
        </div>
        <div class="diary-group" v-if="latest.pressure || latest.emotion">
          <div class="diary-divider"></div>
          <div class="metric">
            <span class="metric-label">主观压力</span>
            <span class="metric-value">{{ pressureLabel(latest.pressure) }}</span>
          </div>
          <div class="metric">
            <span class="metric-label">情绪</span>
            <span class="metric-value emotion">{{ latest.emotion || '—' }}</span>
          </div>
          <div class="metric wide" v-if="latest.attribution">
            <span class="metric-label">归因</span>
            <span class="metric-value text">{{ latest.attribution }}</span>
          </div>
        </div>
      </div>
    </div>
    <a-empty v-else description="暂无健康数据，请先同步" />

    <!-- 历史列表 -->
    <div class="history-section" v-if="records.length > 0">
      <h3 class="section-title">历史记录</h3>
      <a-table
        :columns="columns"
        :data-source="records"
        :pagination="{ pageSize: 14 }"
        row-key="id"
        size="small"
        :scroll="{ x: 700 }"
      >
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'date'">
            {{ record.date }}
          </template>
          <template v-else-if="column.key === 'restingHr'">
            <span :class="hrClass(record.restingHr)">{{ record.restingHr ?? '—' }}</span>
          </template>
          <template v-else-if="column.key === 'sleep'">
            {{ record.sleepSecs ? fmtDuration(record.sleepSecs) : '—' }}
            <span class="cell-sub"> / {{ record.sleepScore ?? '—' }}分</span>
          </template>
          <template v-else-if="column.key === 'pressure'">
            {{ record.pressure ? '●'.repeat(record.pressure) + '○'.repeat(5 - record.pressure) : '—' }}
          </template>
          <template v-else-if="column.key === 'emotion'">
            <span class="emotion">{{ record.emotion || '—' }}</span>
          </template>
        </template>
      </a-table>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { getHealthDaily, importHealthJson, syncIntervals } from '../api/health'
import { message } from 'ant-design-vue'
import { UploadOutlined, SyncOutlined } from '@ant-design/icons-vue'

const records = ref([])
const baselineHr = ref(null)
const baselineSleep = ref(null)
const recordCount = ref(0)
const syncing = ref(false)
const importing = ref(false)

const latest = computed(() => records.value.length > 0 ? records.value[records.value.length - 1] : null)

const columns = [
  { title: '日期', key: 'date', dataIndex: 'date', width: 110 },
  { title: '静息心率', key: 'restingHr', width: 90 },
  { title: '睡眠', key: 'sleep', width: 120 },
  { title: '步数', key: 'steps', dataIndex: 'steps', width: 80 },
  { title: '压力', key: 'pressure', width: 100 },
  { title: '情绪', key: 'emotion', width: 100 }
]

function hrClass(val) {
  if (!val || !baselineHr.value) return ''
  const diff = val - baselineHr.value
  if (diff >= 8) return 'hr-high'
  if (diff >= 4) return 'hr-warn'
  return ''
}
function sleepScoreClass(val) {
  if (!val || !baselineSleep.value) return ''
  if (val < baselineSleep.value - 10) return 'hr-high'
  if (val < baselineSleep.value - 5) return 'hr-warn'
  return ''
}
function fmtDuration(secs) {
  const h = Math.floor(secs / 3600)
  const m = Math.floor((secs % 3600) / 60)
  return h + 'h' + (m > 0 ? m + 'm' : '')
}
function qualityLabel(q) {
  const map = { 1: '优', 2: '良', 3: '中', 4: '差' }
  return map[q] || '—'
}
function pressureLabel(p) {
  if (!p) return '—'
  return '●'.repeat(p) + '○'.repeat(5 - p) + ' ' + p + '/5'
}

async function fetchData() {
  try {
    const from = new Date(Date.now() - 14 * 86400000).toISOString().slice(0, 10)
    const to = new Date().toISOString().slice(0, 10)
    const res = await getHealthDaily(from, to)
    records.value = res.data.records || []
    baselineHr.value = res.data.baselineHr
    baselineSleep.value = res.data.baselineSleep
    recordCount.value = res.data.recordCount
  } catch {
    // 静默失败
  }
}

async function handleJsonUpload(file) {
  importing.value = true
  try {
    const res = await importHealthJson(file)
    message.success(`导入完成：${res.data.totalRecords} 条记录 → ${res.data.daysSaved} 天数据`)
    if (res.data.errors?.length) {
      message.warning(`${res.data.errors.length} 条记录解析失败`)
    }
    await fetchData()
  } catch (e) {
    message.error('导入失败: ' + (e.response?.data?.message || e.message))
  }
  importing.value = false
  return false // 阻止默认上传行为
}

async function syncIntervalsNow() {
  syncing.value = true
  try {
    const today = new Date().toISOString().slice(0, 10)
    const res = await syncIntervals(today)
    message.success(`同步完成：从 ${res.data.from} 到 ${res.data.to}，写入 ${res.data.synced} 条`)
    await fetchData()
  } catch (e) {
    message.error('同步失败: ' + (e.response?.data?.message || e.message))
  }
  syncing.value = false
}

onMounted(fetchData)
</script>

<style scoped>
.health-page {
  max-width: var(--content-wide);
  margin: 0 auto;
}
.page-title {
  font-size: var(--text-xl);
  font-weight: 600;
  color: var(--text-primary);
  margin: 0 0 var(--space-lg);
}

/* 操作栏 */
.action-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-md);
  margin-bottom: var(--space-lg);
  flex-wrap: wrap;
}
.import-actions {
  display: flex;
  gap: var(--space-sm);
  flex-shrink: 0;
}
.baseline-row {
  display: flex;
  align-items: center;
  gap: var(--space-sm);
  margin-bottom: var(--space-lg);
  flex-wrap: wrap;
}
.baseline-card {
  background: var(--bg-card);
  border: 1px solid var(--border-color);
  border-radius: var(--border-radius-sm);
  padding: var(--space-sm) var(--space-md);
  display: flex;
  flex-direction: column;
  gap: 2px;
}
.baseline-label {
  font-size: var(--text-xs);
  color: var(--text-muted);
}
.baseline-value {
  font-size: var(--text-lg);
  font-weight: 600;
  color: var(--text-primary);
}
.baseline-value small {
  font-size: var(--text-xs);
  font-weight: 400;
  color: var(--text-muted);
}

/* 最新卡片 */
.latest-card {
  background: var(--bg-card);
  border: 1px solid var(--border-color);
  border-radius: var(--border-radius-md);
  overflow: hidden;
  margin-bottom: var(--space-lg);
}
.latest-header {
  display: flex;
  align-items: center;
  gap: var(--space-sm);
  padding: var(--space-sm) var(--space-lg);
  border-bottom: 1px solid var(--border-muted);
}
.latest-date {
  font-weight: 600;
  font-size: var(--text-base);
  color: var(--text-primary);
}
.latest-body {
  padding: var(--space-lg);
}
.metric-group {
  display: flex;
  gap: var(--space-lg);
  flex-wrap: wrap;
}
.metric {
  display: flex;
  flex-direction: column;
  gap: 2px;
}
.metric.wide {
  flex-basis: 100%;
}
.metric-label {
  font-size: var(--text-xs);
  color: var(--text-muted);
}
.metric-value {
  font-size: var(--text-base);
  font-weight: 600;
  color: var(--text-primary);
}
.metric-value small {
  font-size: var(--text-xs);
  font-weight: 400;
  color: var(--text-muted);
}
.metric-value.text {
  font-weight: 400;
  font-size: var(--text-sm);
}
.metric-value.emotion {
  color: var(--accent);
}
.diary-group {
  margin-top: var(--space-sm);
  display: flex;
  gap: var(--space-lg);
  flex-wrap: wrap;
}
.diary-divider {
  width: 100%;
  height: 1px;
  background: var(--border-muted);
  margin-bottom: var(--space-xs);
}

/* 颜色标注 */
.hr-high { color: var(--color-error) !important; }
.hr-warn { color: var(--color-warning) !important; }

.cell-sub {
  color: var(--text-muted);
  font-size: var(--text-xs);
}

/* 历史表格 */
.history-section {
  background: var(--bg-card);
  border: 1px solid var(--border-color);
  border-radius: var(--border-radius-md);
  padding: var(--space-lg);
}
.section-title {
  font-size: var(--text-base);
  font-weight: 600;
  color: var(--text-primary);
  margin: 0 0 var(--space-md);
}
</style>
