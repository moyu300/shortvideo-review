import client from './client'

export function fetchOverview(date) {
  return client.get('/admin/stats/overview', { params: date ? { date } : {} })
}

export function fetchCategoryStats(date) {
  return client.get('/admin/stats/category', { params: date ? { date } : {} })
}

export function fetchTrend(start, end) {
  return client.get('/admin/stats/trend', { params: { start, end } })
}

export function flushStats() {
  return client.post('/admin/stats/flush')
}
