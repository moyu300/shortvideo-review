<template>
  <ModalShell
    :open="open"
    :title="title"
    :kicker="kicker"
    width="440px"
    @close="$emit('cancel')"
  >
    <p class="confirm-copy">{{ message }}</p>
    <template #footer>
      <button class="btn ghost" type="button" @click="$emit('cancel')">取消</button>
      <button
        class="btn"
        :class="tone === 'danger' ? 'danger' : 'primary'"
        type="button"
        :disabled="loading"
        @click="$emit('confirm')"
      >
        {{ loading ? '处理中…' : confirmText }}
      </button>
    </template>
  </ModalShell>
</template>

<script setup>
import ModalShell from './ModalShell.vue'

defineProps({
  open: Boolean,
  title: { type: String, default: '确认操作' },
  kicker: { type: String, default: 'CONFIRM' },
  message: { type: String, default: '' },
  confirmText: { type: String, default: '确认' },
  tone: { type: String, default: 'danger' },
  loading: Boolean,
})

defineEmits(['confirm', 'cancel'])
</script>
