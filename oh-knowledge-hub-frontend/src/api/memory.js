import request from './request'

export function readMemory(type) {
  return request.get('/memory/' + type)
}

export function updateMemory(type, content) {
  return request.put('/memory/' + type, { content })
}
