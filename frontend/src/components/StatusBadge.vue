<template>
  <span class="status-badge" :class="`tone-${meta.tone}`">
    <span class="status-dot" />
    {{ meta.label }}
  </span>
</template>

<script setup>
import { computed } from 'vue'

const props = defineProps({
  status: { type: String, default: '' },
})

const map = {
  UPLOADING: { label: '上传中', tone: 'neutral' },
  UPLOADED: { label: '待转码', tone: 'neutral' },
  TRANSCODING: { label: '转码中', tone: 'warm' },
  REVIEWING: { label: '审核中', tone: 'warm' },
  PENDING_REVIEW: { label: '待复审', tone: 'warm' },
  PUBLISHED: { label: '已发布', tone: 'good' },
  REJECTED: { label: '已驳回', tone: 'bad' },
  TAKEN_DOWN: { label: '已下架', tone: 'neutral' },
  FAILED: { label: '失败', tone: 'bad' },
  PENDING: { label: '待处理', tone: 'neutral' },
  RUNNING: { label: '进行中', tone: 'warm' },
  SUCCESS: { label: '成功', tone: 'good' },
  PASS: { label: '审核通过', tone: 'good' },
  REJECT: { label: '审核驳回', tone: 'bad' },
}

const meta = computed(() => map[props.status] || { label: props.status || '未知', tone: 'neutral' })
</script>
