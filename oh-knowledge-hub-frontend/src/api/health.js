import request from './request'

export function getHealthDaily(from, to) {
  return request.get('/health/daily', { params: { from, to } })
}

export function importHealthJson(file) {
  const formData = new FormData()
  formData.append('file', file)
  return request.post('/health/import', formData, {
    headers: { 'Content-Type': 'multipart/form-data' }
  })
}

export function syncIntervals(date) {
  return request.post('/health/sync', { date })
}
