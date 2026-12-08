import request from './request'

export function getDateData(date) {
  return request.get('/health/daily/' + date)
}

export function saveTasks(date, plannedTasks) {
  return request.put('/health/daily/' + date + '/tasks', { plannedTasks })
}

export function getPlanCard(date) {
  return request.get('/health/daily/' + date + '/plan-card')
}

export function generatePlan(date) {
  return request.post('/health/daily/' + date + '/generate-plan')
}
