import request from './request'

// 查询文档评估明细
export function getDocMeta(docId) {
  return request.get(`/score/${docId}`)
}

// 修改总分（manual 覆盖）
export function updateTotalScore(docId, score) {
  return request.put(`/score/${docId}/total`, { score })
}

// 修改维度分（触发公式实时重算）
export function updateDimensionScore(docId, dimension, value) {
  return request.put(`/score/${docId}/dimension`, { dimension, value })
}

// 填写理想分数
export function updateIdealScore(docId, idealScore, notes) {
  return request.post(`/score/${docId}/ideal`, { idealScore, notes })
}

// 分数修改历史
export function getScoreFeedback(docId) {
  return request.get(`/score/${docId}/feedback`)
}

// 评估一篇文档（手动触发）
export function evaluateDoc(docId) {
  return request.post(`/score/evaluate/${docId}`)
}

// 行为埋点（隐式反馈）
export function reportBehavior(docId, action) {
  return request.post(`/score/${docId}/behavior`, { action })
}

// 批量查询分数（列表页）
export function batchMeta(docIds) {
  return request.post('/score/batch', { docIds })
}

// 历史回灌评估
export function rerunHistorical() {
  return request.post('/score/rerun')
}

// 权重拟合预览
export function previewWeights() {
  return request.get('/score/optimize/preview')
}

// 应用拟合权重
export function applyWeights() {
  return request.post('/score/optimize/apply')
}

// 权重版本历史
export function getWeightVersions() {
  return request.get('/score/optimize/versions')
}

// 当前生效权重
export function getCurrentWeights() {
  return request.get('/score/optimize/current')
}
