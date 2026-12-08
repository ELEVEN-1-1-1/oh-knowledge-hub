<template>
  <div class="score-panel">
    <!-- 计算分 + 理想分 -->
    <div class="sp-row">
      <div class="sp-score-box" :class="originClass">
        <span class="sp-label">质量评分</span>
        <a-input-number
          v-if="editing"
          v-model:value="totalInput"
          :min="0" :max="1" :step="0.05" size="small"
          @blur="saveTotal" @pressEnter="saveTotal"
        />
        <span v-else class="sp-value" @click="startEditTotal">
          {{ fmt(totalScore) }}<span v-if="origin === 'manual'" class="sp-mark" title="手动修改过">✎</span>
        </span>
      </div>
      <div class="sp-score-box sp-ideal">
        <span class="sp-label">理想分数</span>
        <a-input-number
          v-if="editingIdeal"
          v-model:value="idealInput"
          :min="0" :max="1" :step="0.05" size="small"
          @blur="saveIdeal" @pressEnter="saveIdeal"
        />
        <span v-else class="sp-value sp-ideal-value" @click="startEditIdeal">
          {{ idealScore != null ? fmt(idealScore) : '—' }}
        </span>
      </div>
    </div>

    <!-- 公式明细 -->
    <div class="sp-detail">
      <div class="sp-toggle" @click="showDetail = !showDetail">
        <span class="sp-arrow" :class="{ open: showDetail }">▸</span>
        查看打分明细
      </div>
      <div v-if="showDetail" class="sp-formula">
        <div class="sp-formula-line">
          {{ fmt(totalScore) }} =
          <template v-for="(dim, i) in dims" :key="dim.key">
            <span class="sp-term">{{ fmt(weights[dim.key]) }}×{{ fmt(breakdown[dim.key]) }}({{ dim.label }})</span>
            <span v-if="i < dims.length - 1" class="sp-plus">+</span>
          </template>
        </div>
        <div class="sp-dims">
          <div v-for="dim in dims" :key="dim.key" class="sp-dim">
            <span class="sp-dim-label">{{ dim.label }}</span>
            <a-input-number
              v-if="editingDim === dim.key"
              v-model:value="dimInputs[dim.key]"
              :min="0" :max="1" :step="0.05" size="small"
              @blur="saveDim(dim.key)" @pressEnter="saveDim(dim.key)"
            />
            <span v-else class="sp-dim-value" @click="startEditDim(dim.key)">
              {{ fmt(breakdown[dim.key]) }}
            </span>
          </div>
        </div>
        <div class="sp-meta" v-if="meta">
          <span>置信度 {{ fmt(confidence) }}</span>
          <span>阶段 {{ stage }}</span>
          <span v-if="idealAt">理想分记录于 {{ fmtDate(idealAt) }}</span>
        </div>
        <div class="sp-actions" v-if="meta">
          <a-button size="small" type="link" @click="runEvaluate">重新评估</a-button>
          <a-button size="small" type="link" @click="$emit('showHistory')">修改历史</a-button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, watch, computed, onMounted } from 'vue'
import { getDocMeta, updateTotalScore, updateDimensionScore, updateIdealScore, evaluateDoc } from '../api/score'
import { message } from 'ant-design-vue'

const props = defineProps({
  docId: { type: Number, required: true }
})
const emit = defineEmits(['showHistory', 'updated'])

const meta = ref(null)
const showDetail = ref(false)
const editing = ref(false)
const editingIdeal = ref(false)
const editingDim = ref(null)
const totalInput = ref(null)
const idealInput = ref(null)
const dimInputs = ref({})

const DIM_LABELS = {
  relevance: '相关性', novelty: '新颖性', actionability: '可执行性',
  trust: '可信度', timeliness: '时效性'
}
const dims = computed(() => Object.keys(DIM_LABELS).map(k => ({ key: k, label: DIM_LABELS[k] })))

const totalScore = computed(() => meta.value?.scoreTotal ?? null)
const idealScore = computed(() => meta.value?.idealScore ?? null)
const origin = computed(() => meta.value?.scoreOrigin ?? 'computed')
const confidence = computed(() => meta.value?.confidence ?? null)
const stage = computed(() => meta.value?.stage ?? '—')
const idealAt = computed(() => meta.value?.idealAt ?? null)
const breakdown = computed(() => {
  try { return JSON.parse(meta.value?.scoreBreakdown || '{}') } catch { return {} }
})
const weights = computed(() => {
  // 后端未提供活跃权重时用默认值；此处按文档 v1.0 初版
  return { relevance: 0.30, novelty: 0.25, actionability: 0.20, trust: 0.15, timeliness: 0.10 }
})
const originClass = computed(() => ({ 'sp-manual': origin.value === 'manual' }))

function fmt(v) { return v == null ? '—' : Number(v).toFixed(2) }
function fmtDate(d) { return d ? new Date(d).toLocaleDateString() : '' }

async function load() {
  try {
    const r = await getDocMeta(props.docId)
    meta.value = r?.data ?? r ?? null
  } catch (e) { /* 未评估时静默 */ }
}
watch(() => props.docId, load, { immediate: true })

function startEditTotal() { if (meta.value) { totalInput.value = Number(meta.value.scoreTotal ?? 0); editing.value = true } }
async function saveTotal() {
  editing.value = false
  if (totalInput.value == null || meta.value == null) return
  try {
    const r = await updateTotalScore(props.docId, Number(totalInput.value))
    meta.value = r?.data ?? meta.value
    message.success('总分已更新')
    emit('updated')
  } catch (e) {}
}

function startEditIdeal() { idealInput.value = Number(meta.value?.idealScore ?? 0); editingIdeal.value = true }
async function saveIdeal() {
  editingIdeal.value = false
  if (idealInput.value == null) return
  try {
    const r = await updateIdealScore(props.docId, Number(idealInput.value), null)
    meta.value = r?.data ?? meta.value
    message.success('理想分数已记录，将用于权重优化')
    emit('updated')
  } catch (e) {}
}

function startEditDim(key) { dimInputs.value[key] = Number(breakdown.value[key] ?? 0); editingDim.value = key }
async function saveDim(key) {
  editingDim.value = null
  if (dimInputs.value[key] == null || meta.value == null) return
  try {
    const r = await updateDimensionScore(props.docId, key, Number(dimInputs.value[key]))
    meta.value = r?.data ?? meta.value
    message.success('维度分已更新，总分已重算')
    emit('updated')
  } catch (e) {}
}

async function runEvaluate() {
  try {
    const r = await evaluateDoc(props.docId)
    meta.value = r?.data ?? meta.value
    message.success('重新评估完成')
    emit('updated')
  } catch (e) {}
}

defineExpose({ load })
</script>

<style scoped>
.score-panel {
  font-size: 12px;
  color: var(--text-secondary, #64748b);
}
.sp-row { display: flex; gap: 12px; }
.sp-score-box {
  display: flex; align-items: center; gap: 6px;
  background: #fff; border: 1px solid var(--border, #e2e8f0);
  border-radius: 6px; padding: 4px 10px;
}
.sp-score-box.sp-manual { border-color: #f59e0b; background: #fffbeb; }
.sp-label { font-size: 11px; color: #94a3b8; }
.sp-value { font-size: 14px; font-weight: 600; color: #1e293b; cursor: pointer; }
.sp-mark { color: #f59e0b; font-size: 11px; }
.sp-ideal .sp-ideal-value { color: #8b5cf6; }
.sp-detail { margin-top: 6px; }
.sp-toggle { cursor: pointer; color: #94a3b8; user-select: none; }
.sp-arrow { display: inline-block; transition: transform .15s; font-size: 10px; }
.sp-arrow.open { transform: rotate(90deg); }
.sp-formula { margin-top: 6px; background: #f8fafc; border-radius: 6px; padding: 8px 10px; }
.sp-formula-line { word-break: break-all; line-height: 1.7; color: #475569; }
.sp-term { color: #334155; }
.sp-plus { color: #94a3b8; margin: 0 4px; }
.sp-dims { display: flex; flex-wrap: wrap; gap: 8px; margin-top: 8px; }
.sp-dim { display: flex; align-items: center; gap: 4px; background: #fff; border: 1px solid #e2e8f0; border-radius: 4px; padding: 2px 8px; }
.sp-dim-label { color: #94a3b8; font-size: 11px; }
.sp-dim-value { color: #334155; cursor: pointer; }
.sp-meta { display: flex; gap: 12px; margin-top: 8px; color: #94a3b8; font-size: 11px; }
.sp-actions { margin-top: 4px; }
</style>
