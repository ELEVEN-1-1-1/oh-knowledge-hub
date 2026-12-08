import request from './request'

export function listPoolFiles() {
  return request.get('/pool/list')
}

export function readPoolFile(filepath) {
  return request.get('/pool/file', { params: { path: filepath } })
}

export function savePoolFile(filepath, content) {
  return request.put('/pool/file', { content }, { params: { path: filepath } })
}

export function searchPool(keyword) {
  return request.get('/pool/search', { params: { q: keyword } })
}

export function importToKb(filepath, category, title) {
  return request.post('/pool/import', { path: filepath, category, title })
}
