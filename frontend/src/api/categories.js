import client from './client'

export function fetchTree() {
  return client.get('/admin/category/tree')
}

export function fetchCategories() {
  return client.get('/admin/category/list')
}

export function createCategory(payload) {
  return client.post('/admin/category', payload)
}

export function updateCategory(id, payload) {
  return client.put(`/admin/category/${id}`, payload)
}

export function deleteCategory(id) {
  return client.delete(`/admin/category/${id}`)
}
