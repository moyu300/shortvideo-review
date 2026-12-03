import client from './client'

export function pageVideos(params) {
  return client.get('/admin/video/page', { params })
}

export function getVideo(id) {
  return client.get(`/admin/video/${id}`)
}

export function fetchPlayback(id) {
  return client.get(`/admin/video/${id}/playback`)
}

export function initUpload(payload) {
  return client.post('/admin/video/upload/init', payload)
}

export function uploadPart(uploadId, partNumber, file) {
  const form = new FormData()
  form.append('file', file)
  return client.put(
    `/admin/video/upload/${encodeURIComponent(uploadId)}/part?partNumber=${partNumber}`,
    form,
    { timeout: 300000 },
  )
}

export function getUploadSession(uploadId) {
  return client.get(`/admin/video/upload/${encodeURIComponent(uploadId)}`)
}

export function completeUpload(uploadId) {
  return client.post(`/admin/video/upload/${encodeURIComponent(uploadId)}/complete`)
}

export function abortUpload(uploadId) {
  return client.delete(`/admin/video/upload/${encodeURIComponent(uploadId)}`)
}

export function takedownVideo(id, reason) {
  return client.post(`/admin/video/${id}/takedown`, { reason })
}

export function republishVideo(id) {
  return client.post(`/admin/video/${id}/republish`)
}
