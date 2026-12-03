export const PENDING_KEY = 'fr_pending_upload'

export function readPending() {
  try {
    return JSON.parse(localStorage.getItem(PENDING_KEY) || 'null')
  } catch {
    return null
  }
}

export function savePending(pending) {
  localStorage.setItem(PENDING_KEY, JSON.stringify(pending))
}

export function clearPending() {
  localStorage.removeItem(PENDING_KEY)
}
