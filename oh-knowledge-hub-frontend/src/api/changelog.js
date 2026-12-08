import request from './request'

export function getChangelog() {
  return request.get('/changelog')
}

export function createChangelog(data) {
  return request.post('/changelog', data)
}

export function deleteChangelog(id) {
  return request.delete(`/changelog/${id}`)
}
