import request from './request'

// === 个人知识库 ===
export function listPersonalDocs(q, category, sortBy = 'updatedAt', sortDir = 'desc') {
  return request.get('/kb/personal/docs', { params: { q, category, sortBy, sortDir } })
}

export function listCategories() {
  return request.get('/kb/personal/categories')
}

export function getSimilarDocs(id) {
  return request.get(`/kb/personal/docs/${id}/similar`)
}

export function createPersonalDoc(data) {
  return request.post('/kb/personal/docs', data)
}

export function getPersonalDoc(id) {
  return request.get(`/kb/personal/docs/${id}`)
}

export function updatePersonalDoc(id, data) {
  return request.put(`/kb/personal/docs/${id}`, data)
}

export function deletePersonalDoc(id) {
  return request.delete(`/kb/personal/docs/${id}`)
}

export function importMd(file) {
  const formData = new FormData()
  formData.append("file", file)
  return request.post("/kb/personal/import-md", formData, {
    headers: { "Content-Type": "multipart/form-data" },
    timeout: 60000
  })
}

export function exportDoc(id) {
  return request.get(`/kb/personal/docs/${id}/export.md`, { responseType: 'blob' })
}

// === 小组库 ===
export function listOrgDocs() {
  return request.get('/kb/org/docs')
}

// === 图可视化 ===
export function fetchGraphViz() {
  return request.get('/kb/graph/viz')
}

export function fetchNodeSubgraph(docId, depth = 1) {
  return request.get(`/kb/graph/viz/${docId}`, { params: { depth } })
}

export function manualLink(srcDocId, dstDocId, relation) {
  return request.post('/kb/graph/link', { srcDocId, dstDocId, relation })
}

export function unlinkEdge(edgeId) {
  return request.delete(`/kb/graph/unlink/${edgeId}`)
}

export function triggerBackfill() {
  return request.post('/kb/graph/backfill', null, { timeout: 120000 })
}
