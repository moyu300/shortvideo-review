import { computed, reactive } from 'vue'

const TOKEN_KEY = 'fr_token'
const USER_KEY = 'fr_user'

function parseUser(raw) {
  try {
    return raw ? JSON.parse(raw) : null
  } catch {
    return null
  }
}

const state = reactive({
  token: localStorage.getItem(TOKEN_KEY) || '',
  user: parseUser(localStorage.getItem(USER_KEY)),
})

export function getStoredToken() {
  return localStorage.getItem(TOKEN_KEY) || ''
}

export function getToken() {
  return state.token
}

export function setSession(data) {
  state.token = data.accessToken
  state.user = { id: data.userId, username: data.username }
  localStorage.setItem(TOKEN_KEY, state.token)
  localStorage.setItem(USER_KEY, JSON.stringify(state.user))
}

export function clearSession() {
  state.token = ''
  state.user = null
  localStorage.removeItem(TOKEN_KEY)
  localStorage.removeItem(USER_KEY)
}

export function useAuth() {
  return {
    state,
    isAuthenticated: computed(() => !!state.token),
    initials: computed(() => (state.user?.username || 'FR').slice(0, 2).toUpperCase()),
    setSession,
    clearSession,
  }
}
