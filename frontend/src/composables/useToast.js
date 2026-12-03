import { reactive } from 'vue'

const items = reactive([])
let seq = 0

function remove(id) {
  const index = items.findIndex((item) => item.id === id)
  if (index >= 0) items.splice(index, 1)
}

function push(type, message, duration = 3200) {
  const id = ++seq
  items.push({ id, type, message })
  window.setTimeout(() => remove(id), duration)
}

export function useToast() {
  return {
    items,
    remove,
    success: (message) => push('success', message),
    error: (message) => push('error', message, 4600),
    info: (message) => push('info', message),
  }
}
