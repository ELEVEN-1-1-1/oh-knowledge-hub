import request from './request'

export function createSession(data) {
  return request.post('/ai/sessions', data)
}

export function getMessages(sessionId) {
  return request.get(`/ai/sessions/${sessionId}/messages`)
}

export function getSessions() {
  return request.get('/ai/sessions')
}

export function deleteLastRound(sessionId) {
  return request.delete(`/ai/sessions/${sessionId}/messages/last-round`)
}

export function deleteSession(sessionId) {
  return request.delete(`/ai/sessions/${sessionId}`)
}

export function updateSessionPin(sessionId, pinned) {
  return request.put(`/ai/sessions/${sessionId}/pin`, { pinned })
}

export function updateSessionTitle(sessionId, title) {
  return request.put(`/ai/sessions/${sessionId}/title`, { title })
}
