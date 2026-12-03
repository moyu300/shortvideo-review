import client from './client'

export function login(payload) {
  return client.post('/auth/login', payload)
}

export function refreshToken(refreshToken) {
  return client.post('/auth/refresh', { refreshToken })
}

export function logout() {
  return client.post('/auth/logout')
}
