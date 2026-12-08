import request from './request'

export function getLlmConfig() {
  return request.get('/config/llm')
}

export function getPersistedConfig() {
  return request.get('/config/llm/persisted')
}

export function updateLlmConfig(data) {
  return request.post('/config/llm', data)
}

export function getHealthConfig() {
  return request.get('/config/health')
}

export function updateHealthConfig(data) {
  return request.put('/config/health', data)
}
