import client from './client'

export function fetchTags(type, status) {
  return client.get('/admin/tag/list', {
    params: { type: type || undefined, status: status ?? undefined },
  })
}

export function createTag(payload) {
  return client.post('/admin/tag', payload)
}

export function updateTag(id, payload) {
  return client.put(`/admin/tag/${id}`, payload)
}

export function deleteTag(id) {
  return client.delete(`/admin/tag/${id}`)
}

export function fetchVideoTags(videoId) {
  return client.get(`/admin/tag/video/${videoId}`)
}

export function bindVideoTags(videoId, tagIds) {
  return client.put(`/admin/tag/video/${videoId}`, { tagIds })
}
