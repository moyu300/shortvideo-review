import client from './client'

export function fetchTasks(videoId) {
  return client.get(`/admin/review/tasks/${videoId}`)
}

export function fetchRecords(videoId) {
  return client.get(`/admin/review/records/${videoId}`)
}

export function requeueReview(videoId) {
  return client.post(`/admin/review/requeue/${videoId}`)
}

export function manualReview(videoId, payload) {
  return client.post(`/admin/review/${videoId}/manual`, payload)
}
