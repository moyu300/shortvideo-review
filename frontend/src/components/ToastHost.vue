<template>
  <Teleport to="body">
    <div class="toast-host" aria-live="polite">
      <TransitionGroup name="toast">
        <div
          v-for="item in items"
          :key="item.id"
          class="toast"
          :class="item.type"
          @click="remove(item.id)"
        >
          <Icon
            :name="item.type === 'success' ? 'check' : item.type === 'error' ? 'alert' : 'spark'"
            :size="16"
          />
          <span class="toast-text">{{ item.message }}</span>
          <button class="toast-close" type="button" @click.stop="remove(item.id)" aria-label="关闭">
            <Icon name="close" :size="13" />
          </button>
        </div>
      </TransitionGroup>
    </div>
  </Teleport>
</template>

<script setup>
import { useToast } from '../composables/useToast'
import Icon from './Icon.vue'

const { items, remove } = useToast()
</script>
