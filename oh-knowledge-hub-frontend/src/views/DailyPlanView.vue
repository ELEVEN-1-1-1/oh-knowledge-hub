<template>
  <div class="plan-page">
    <h1 class="page-title">每日行程</h1>

    <!-- 日期翻页 -->
    <div class="date-nav">
      <a-button shape="circle" @click="goDay(-1)" :disabled="loading"><LeftOutlined /></a-button>
      <a-date-picker v-model:value="selectedDate" :allowClear="false" @change="loadDate" class="date-picker" />
      <a-button shape="circle" @click="goDay(1)" :disabled="loading"><RightOutlined /></a-button>
      <span class="date-weekday">{{ weekdayLabel }}</span>
    </div>

    <!-- 今日状态 -->
    <div class="status-card" v-if="status.bodyState">
      <div class="status-grid">
        <div class="stat-item" v-if="status.restingHr != null">
          <span class="stat-label">静息心率</span>
          <span class="stat-value">{{ status.restingHr }} <small>bpm</small></span>
          <span v-if="status.hrDiff" class="stat-diff" :class="status.hrDiff > 0 ? 'up' : 'down'">
            {{ status.hrDiff > 0 ? '+' : '' }}{{ status.hrDiff }}
          </span>
        </div>
        <div class="stat-item" v-if="status.sleepScore != null">
          <span class="stat-label">睡眠评分</span>
          <span class="stat-value">{{ status.sleepScore }}</span>
        </div>
        <div class="stat-item" v-if="status.sleepHours">
          <span class="stat-label">睡眠时长</span>
          <span class="stat-value">{{ status.sleepHours }}</span>
        </div>
        <div class="stat-item" v-if="status.pressure">
          <span class="stat-label">主观压力</span>
          <span class="stat-value">{{ status.pressure }}/5</span>
        </div>
        <div class="stat-item" v-if="status.bodyState">
          <span class="stat-label">身体状态</span>
          <span class="stat-value" :class="bodyStateClass">{{ status.bodyState }}</span>
        </div>
        <div class="stat-item" v-if="status.mindState">
          <span class="stat-label">心理承受</span>
          <span class="stat-value" :class="mindStateClass">{{ status.mindState }}</span>
        </div>
      </div>
    </div>
    <a-empty v-else-if="!loading" description="该日暂无健康数据" />

    <!-- 行程方案 -->
    <div class="plan-card" v-if="planCardContent">
      <div class="plan-card-header">
        <h3>📋 今日行程</h3>
        <a-button size="small" @click="generatePlanCard" :loading="generating" type="primary" ghost>
          重新生成
        </a-button>
      </div>
      <div class="plan-card-body" v-html="renderedPlan"></div>
    </div>
    <div class="plan-card empty-card" v-else-if="status.bodyState">
      <div style="text-align:center;padding:24px 0">
        <span style="color:var(--text-muted)">暂未生成行程方案</span>
        <br/>
        <a-button type="primary" @click="generatePlanCard" :loading="generating"
          style="margin-top:12px" :disabled="!tasksText">
          生成行程方案
        </a-button>
      </div>
    </div>

    <!-- 待办编辑区 -->
    <div class="tasks-card">
      <h3>📝 今日待办</h3>
      <a-textarea
        v-model:value="tasksText"
        :rows="6"
        placeholder="每行一条，标注性质（重要/次要/放松/社交），例如：&#10;科目三模拟练习（重要）&#10;SpringBoot 第8章（重要）&#10;打1小时游戏（放松）"
        @blur="saveTasksNow"
        class="tasks-input"
      />
      <div class="tasks-footer">
        <span class="tasks-hint">离开焦点自动保存 · {{ tasksSaved ? '已保存' : '未保存' }}</span>
        <div class="tasks-footer-right">
          <a-upload :show-upload-list="false" :before-upload="importMdTasks" accept=".md,.txt">
            <a-button size="small">导入 MD</a-button>
          </a-upload>
          <a-button type="primary" @click="generatePlanCard" :loading="generating" :disabled="!tasksText">
            生成行程方案
          </a-button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, watch } from 'vue'
import { message } from 'ant-design-vue'
import { LeftOutlined, RightOutlined } from '@ant-design/icons-vue'
import dayjs from 'dayjs'
import { getDateData, saveTasks, getPlanCard, generatePlan } from '../api/plan'

const selectedDate = ref(dayjs())
const loading = ref(false)
const generating = ref(false)
const tasksText = ref('')
const tasksSaved = ref(true)
const planCardContent = ref('')
const status = ref({})

const weekdayLabel = computed(() => {
  const d = selectedDate.value
  if (!d) return ''
  const days = ['周日', '周一', '周二', '周三', '周四', '周五', '周六']
  return days[d.day()]
})

const bodyStateClass = computed(() => ({
  'text-success': status.value.bodyState === '良好',
  'text-warn': status.value.bodyState === '疲劳',
  'text-danger': status.value.bodyState === '透支'
}))

const mindStateClass = computed(() => ({
  'text-success': status.value.mindState === '高承受',
  'text-warn': status.value.mindState === '中承受',
  'text-danger': status.value.mindState === '低承受'
}))

const renderedPlan = computed(() => {
  if (!planCardContent.value) return ''
  // 简单渲染：换行 → <br>，加粗保留
  return planCardContent.value
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/\*\*(.+?)\*\*/g, '<strong>$1</strong>')
    .replace(/\n/g, '<br>')
})

async function loadDate(d) {
  const date = d ? d.format('YYYY-MM-DD') : selectedDate.value.format('YYYY-MM-DD')
  loading.value = true

  // 加载健康数据
  try {
    const res = await getDateData(date)
    const rec = res.data.record || {}
    const baseHr = res.data.baselineHr
    const baseSleep = res.data.baselineSleep

    // 状态推断——有身体数据但无健康卡时不推算，标注暂无
    const hasBodyData = rec.restingHr != null || rec.sleepScore != null
    let bodyState = hasBodyData ? '暂无' : null
    let mindState = hasBodyData ? '暂无' : null

    status.value = {
      bodyState,
      mindState,
      restingHr: rec.restingHr,
      sleepScore: rec.sleepScore ? Math.round(rec.sleepScore) : null,
      sleepHours: rec.sleepSecs ? (rec.sleepSecs / 3600).toFixed(1) + 'h' : null,
      pressure: rec.pressure,
      emotion: rec.emotion,
      hrDiff: baseHr && rec.restingHr ? rec.restingHr - baseHr : null,
      hrBaseline: baseHr,
      sleepBaseline: baseSleep ? Math.round(baseSleep) : null
    }

    // 加载待办
    tasksText.value = rec.plannedTasks || ''
    tasksSaved.value = true

  } catch {
    status.value = {}
    tasksText.value = ''
  }

  // 加载行程方案
  try {
    const r = await getPlanCard(date)
    planCardContent.value = r.data.found ? r.data.content : ''
  } catch {
    planCardContent.value = ''
  }

  loading.value = false
}

function goDay(offset) {
  selectedDate.value = selectedDate.value.add(offset, 'day')
  loadDate()
}

async function saveTasksNow() {
  const date = selectedDate.value.format('YYYY-MM-DD')
  try {
    await saveTasks(date, tasksText.value)
    tasksSaved.value = true
  } catch {
    // 静默失败
  }
}

async function generatePlanCard() {
  if (!tasksText.value.trim()) {
    message.warning('请先填写待办')
    return
  }
  // 先保存
  await saveTasksNow()
  generating.value = true
  const date = selectedDate.value.format('YYYY-MM-DD')
  try {
    const res = await generatePlan(date)
    if (res.data.generated) {
      planCardContent.value = res.data.content
      message.success('行程方案已生成')
    } else {
      message.info(res.data.reason || '生成失败')
    }
  } catch (e) {
    message.error('生成失败: ' + (e.response?.data?.message || e.message))
  }
  generating.value = false
}

async function importMdTasks(file) {
  try {
    const text = await file.text()
    const today = dayjs()
    const lines = text.split('\n')

    // 第一遍：扫出所有周标题及其行号、日期范围
    const weeks = []
    for (let i = 0; i < lines.length; i++) {
      const m = lines[i].match(/##\s+第[一二三四五六七八九十]+周[：:]?\s*(\d{1,2})\/(\d{1,2})\s*[—\-~]\s*(\d{1,2})\/(\d{1,2})/)
      if (m) {
        const year = today.year()
        const start = new Date(year, parseInt(m[1]) - 1, parseInt(m[2]))
        const end = new Date(year, parseInt(m[3]) - 1, parseInt(m[4]))
        weeks.push({ start, end, startLine: i })
      }
    }

    // 找到当前所在周
    let targetStartLine = 0
    let targetEndLine = lines.length
    if (weeks.length > 0) {
      let found = false
      for (let w = 0; w < weeks.length; w++) {
        const wk = weeks[w]
        const nextStartLine = w < weeks.length - 1 ? weeks[w + 1].startLine : lines.length
        if (today.toDate() >= wk.start && today.toDate() <= wk.end) {
          targetStartLine = wk.startLine
          targetEndLine = nextStartLine
          found = true
          break
        }
      }
      // 如果没找到匹配周，默认取第一个周
      if (!found) {
        targetStartLine = weeks[0].startLine
        targetEndLine = weeks.length > 1 ? weeks[1].startLine : lines.length
      }
    }

    // 第二遍：在目标范围内提取未完成的任务
    const taskLines = []
    for (let i = targetStartLine; i < targetEndLine; i++) {
      const trimmed = lines[i].trim()
      const m = trimmed.match(/^[-*]\s+(\[[ xX]\])?\s*(.+)/)
      if (m && m[1] !== '[x]' && m[1] !== '[X]') {
        taskLines.push(m[2].trim())
      }
    }

    if (taskLines.length > 0) {
      tasksText.value = taskLines.join('\n')
      tasksSaved.value = false
      await saveTasksNow()
      message.success(`已导入 ${taskLines.length} 条待办（当前周，已完成已过滤）`)
    } else {
      // 无周信息时退回到全文提取（去完成）
      const fallback = []
      for (const line of lines) {
        const m = line.match(/^[-*]\s+(\[[ xX]\])?\s*(.+)/)
        if (m && m[1] !== '[x]' && m[1] !== '[X]') {
          fallback.push(m[2].trim())
        }
      }
      if (fallback.length > 0) {
        tasksText.value = fallback.join('\n')
        tasksSaved.value = false
        await saveTasksNow()
        message.success(`已导入 ${fallback.length} 条待办（全文未完成项）`)
      } else {
        message.info('文件中未找到待办项（已完成已过滤）')
      }
    }
  } catch (e) {
    message.error('导入失败: ' + e.message)
  }
  return false
}

onMounted(() => loadDate())
</script>

<style scoped>
.plan-page { max-width: var(--content-wide); margin: 0 auto; }

/* 日期导航 */
.date-nav {
  display: flex; align-items: center; gap: var(--space-sm);
  margin-bottom: var(--space-lg);
}
.date-picker { width: 160px; }
.date-weekday {
  font-size: var(--text-base); font-weight: 600; color: var(--text-secondary);
  margin-left: var(--space-sm);
}

/* 状态卡片 */
.status-card {
  background: var(--bg-card); border: 1px solid var(--border-color);
  border-radius: var(--border-radius-md); padding: var(--space-md) var(--space-lg);
  margin-bottom: var(--space-md);
}
.status-grid { display: flex; gap: var(--space-xl); flex-wrap: wrap; }
.stat-item { display: flex; flex-direction: column; gap: 2px; }
.stat-label { font-size: var(--text-xs); color: var(--text-muted); }
.stat-value { font-size: var(--text-base); font-weight: 600; color: var(--text-primary); }
.stat-value small { font-size: var(--text-xs); font-weight: 400; color: var(--text-muted); }
.stat-diff { font-size: var(--text-xs); margin-left: 2px; }
.stat-diff.up { color: var(--color-warning); }
.stat-diff.down { color: var(--color-success); }
.text-success { color: var(--color-success); }
.text-warn { color: var(--color-warning); }
.text-danger { color: var(--color-error); }

/* 行程卡 */
.plan-card {
  background: var(--bg-card); border: 1px solid var(--border-color);
  border-radius: var(--border-radius-md); padding: var(--space-lg); margin-bottom: var(--space-md);
}
.plan-card-header { display: flex; justify-content: space-between; align-items: center; margin-bottom: var(--space-md); }
.plan-card-header h3 { margin: 0; font-size: var(--text-base); }
.plan-card-body :deep(p) { margin: var(--space-xs) 0; }
.plan-card-body :deep(strong) { color: var(--text-primary); }
.empty-card { min-height: 120px; display: flex; align-items: center; justify-content: center; }

/* 待办 */
.tasks-card {
  background: var(--bg-card); border: 1px solid var(--border-color);
  border-radius: var(--border-radius-md); padding: var(--space-lg);
}
.tasks-card h3 { margin: 0 0 var(--space-md); font-size: var(--text-base); }
.tasks-input { font-family: var(--font-mono); font-size: var(--text-sm); }
.tasks-footer {
  display: flex; justify-content: space-between; align-items: center; margin-top: var(--space-sm);
}
.tasks-footer-right {
  display: flex; gap: var(--space-sm);
}
.tasks-hint { font-size: var(--text-xs); color: var(--text-muted); }
</style>
