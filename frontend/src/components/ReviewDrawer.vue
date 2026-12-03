<template>
  <Teleport to="body">
    <Transition name="drawer">
      <div v-if="open" class="drawer-backdrop" @click.self="$emit('close')">
        <aside class="drawer" role="dialog" aria-modal="true" aria-label="审核状态">
          <header class="drawer-head">
            <div>
              <p class="kicker">REVIEW LOG</p>
              <h2>{{ video?.title || '审核状态' }}</h2>
            </div>
            <button class="icon-btn" type="button" aria-label="关闭" @click="$emit('close')">
              <Icon name="close" :size="18" />
            </button>
          </header>

          <div class="drawer-body">
            <div v-if="video" class="drawer-section">
              <div class="summary-grid">
                <div class="summary-item">
                  <span>状态</span>
                  <StatusBadge :status="video.status" />
                </div>
                <div class="summary-item">
                  <span>文件</span>
                  <strong>{{ video.fileName }}</strong>
                </div>
                <div class="summary-item">
                  <span>大小</span>
                  <strong class="mono">{{ formatSize(video.sizeBytes) }}</strong>
                </div>
                <div class="summary-item">
                  <span>时长</span>
                  <strong class="mono">{{ displayDuration }}</strong>
                </div>
                <div class="summary-item">
                  <span>分辨率</span>
                  <strong class="mono">{{ resolution || '—' }}</strong>
                </div>
                <div class="summary-item">
                  <span>分类</span>
                  <strong>{{ categoryPath }}</strong>
                </div>
                <div class="summary-item" style="grid-column: 1 / -1">
                  <span>标签</span>
                  <div v-if="videoTags.length" class="tag-display">
                    <span
                      v-for="tag in videoTags"
                      :key="tag.id"
                      class="tag-chip static"
                      :class="tag.type === 'RISK' ? 'tag-chip-risk' : 'tag-chip-content'"
                    >
                      {{ tag.name }}
                    </span>
                  </div>
                  <strong v-else>—</strong>
                </div>
                <div class="summary-item" style="grid-column: 1 / -1">
                  <span>Object Key</span>
                  <strong class="mono" style="font-size: 10px">{{ video.objectKey }}</strong>
                </div>
              </div>
            </div>

            <div class="drawer-section">
              <div class="drawer-section-title">
                <h3>视频预览</h3>
                <span class="kicker">PLAYBACK · PRESIGNED URL</span>
              </div>
              <video
                v-if="playbackUrl"
                ref="player"
                class="review-player"
                controls
                preload="metadata"
                :src="playbackUrl"
                @loadedmetadata="onMetadata"
                @error="onPlaybackError"
              />
              <div v-else class="empty-state player-empty">
                <span v-if="playbackLoading" class="spinner dark" />
                <p v-else>{{ playbackError || '暂无播放地址' }}</p>
              </div>
            </div>

            <div class="drawer-section">
              <div class="drawer-section-title">
                <h3>机器审核</h3>
                <span class="kicker">MACHINE SCREENING</span>
              </div>
              <div v-if="machineRecord" class="machine-card" :class="{ reject: machineRecord.result === 'REJECT' }">
                <div class="machine-head">
                  <StatusBadge :status="machineRecord.result" />
                  <span class="machine-source">规则模拟</span>
                </div>
                <p class="machine-reason">{{ machineRecord.reason }}</p>
                <div v-if="machineRecord.findings?.length" class="finding-list">
                  <button
                    v-for="finding in machineRecord.findings"
                    :key="finding.id"
                    class="finding-item"
                    type="button"
                    @click="seekTo(finding)"
                  >
                    <span class="finding-time mono">{{ formatRange(finding.startSec, finding.endSec) }}</span>
                    <span class="finding-label">{{ finding.label }}</span>
                    <span class="finding-confidence mono">{{ finding.confidence }}%</span>
                    <Icon name="play" :size="12" />
                  </button>
                </div>
                <p v-else class="machine-empty">未命中风险片段</p>
                <p class="machine-note">规则模拟结果，可替换为真实 AI / 云审核</p>
              </div>
              <div v-else class="empty-state">
                <div class="empty-icon"><Icon name="shield" :size="20" /></div>
                <p>机器审核尚未完成</p>
              </div>
            </div>

            <div v-if="video?.status === 'PENDING_REVIEW'" class="drawer-section">
              <div class="drawer-section-title">
                <h3>人工复审</h3>
                <span class="kicker">MANUAL REVIEW</span>
              </div>
              <p v-if="machineRecord?.result === 'REJECT'" class="machine-hint">
                机器建议驳回{{ machineRecord.riskTags ? `：${machineRecord.riskTags}` : '' }}，请人工确认。
              </p>
              <div class="form-grid">
                <div class="field">
                  <label>审核结论</label>
                  <select v-model="manualResult" @change="applyMachineSuggestion">
                    <option value="PASS">通过并发布</option>
                    <option value="REJECT">驳回</option>
                  </select>
                </div>
                <div class="field">
                  <label>审核意见</label>
                  <input v-model="manualReason" placeholder="可选，例如：内容正常 / 命中违规点" />
                </div>
                <div v-if="manualResult === 'REJECT'" class="field" style="grid-column: 1 / -1">
                  <label>风险标签 <span class="field-hint">驳回必填</span></label>
                  <div v-if="riskGroups.length" class="tag-picker">
                    <div v-for="group in riskGroups" :key="group.code" class="tag-picker-group">
                      <span class="tag-picker-label">{{ groupLabel('RISK', group.code) }}</span>
                      <div class="tag-picker-items">
                        <button
                          v-for="tag in group.items"
                          :key="tag.id"
                          class="tag-pick"
                          :class="{ active: selectedRiskTagIds.includes(tag.id) }"
                          type="button"
                          @click="toggleRiskTag(tag.id)"
                        >
                          {{ tag.name }}
                          <span v-if="tag.severity" class="severity" :class="`severity-${tag.severity.toLowerCase()}`">
                            {{ SEVERITY_LABELS[tag.severity] }}
                          </span>
                        </button>
                      </div>
                    </div>
                  </div>
                  <p v-else class="field-hint">还没有风险标签，请先到标签管理创建。</p>
                  <p v-if="manualResult === 'REJECT' && !selectedRiskTagIds.length" class="field-hint warn">
                    驳回前请选择至少一个风险标签
                  </p>
                </div>
                <button
                  class="btn primary"
                  type="button"
                  :disabled="actionLoading || (manualResult === 'REJECT' && !selectedRiskTagIds.length)"
                  @click="submitManual"
                >
                  <span v-if="actionLoading" class="spinner" />
                  确认复审
                </button>
              </div>
            </div>

            <div v-if="video && ['PUBLISHED', 'TAKEN_DOWN'].includes(video.status)" class="drawer-section">
              <div class="drawer-section-title">
                <h3>运营操作</h3>
                <span class="kicker">LIFECYCLE</span>
              </div>
              <template v-if="video.status === 'PUBLISHED'">
                <div class="field">
                  <label>下架原因</label>
                  <input v-model="takedownReason" placeholder="可选，例如：版权问题" />
                </div>
                <button
                  class="btn danger"
                  type="button"
                  style="margin-top: 12px"
                  :disabled="actionLoading"
                  @click="takedown"
                >
                  <span v-if="actionLoading" class="spinner" />
                  下架视频
                </button>
              </template>
              <template v-else>
                <button class="btn primary" type="button" :disabled="actionLoading" @click="republish">
                  <span v-if="actionLoading" class="spinner" />
                  重新上架
                </button>
              </template>
            </div>

            <div class="drawer-section">
              <div class="drawer-section-title">
                <h3>任务流水</h3>
                <button
                  v-if="canRequeue"
                  class="btn ghost sm"
                  type="button"
                  :disabled="requeueing"
                  @click="requeue"
                >
                  <Icon name="refresh" :size="14" />
                  重新入队
                </button>
              </div>

              <div v-if="loading" class="empty-state">
                <span class="spinner dark" />
              </div>
              <div v-else-if="tasks.length" class="timeline">
                <div v-for="task in tasks" :key="task.id" class="timeline-item">
                  <div class="timeline-top">
                    <span class="timeline-title">{{ typeLabel(task.taskType) }}</span>
                    <StatusBadge :status="task.status" />
                  </div>
                  <p class="timeline-meta">
                    #{{ task.id }} · 尝试 {{ task.attempts }} 次 ·
                    {{ formatTime(task.updateTime || task.createTime) }}
                  </p>
                  <p v-if="task.errorMsg" class="timeline-note error">{{ task.errorMsg }}</p>
                </div>
              </div>
              <div v-else class="empty-state">
                <div class="empty-icon"><Icon name="clock" :size="20" /></div>
                <p>还没有任务记录</p>
              </div>
            </div>

            <div class="drawer-section">
              <div class="drawer-section-title">
                <h3>审核记录</h3>
              </div>
              <div v-if="records.length" class="timeline">
                <div v-for="record in records" :key="record.id" class="timeline-item">
                  <div class="timeline-top">
                    <span class="timeline-title">
                      {{ record.reviewType === 'MANUAL' ? '人工审核' : '自动审核' }}
                    </span>
                    <StatusBadge :status="record.result" />
                  </div>
                  <p class="timeline-meta">{{ formatFullTime(record.createTime) }}</p>
                  <p v-if="record.riskTags" class="timeline-tags">风险标签：{{ record.riskTags }}</p>
                  <p class="timeline-note">{{ record.reason || '—' }}</p>
                </div>
              </div>
              <div v-else class="empty-state">
                <div class="empty-icon"><Icon name="shield" :size="20" /></div>
                <p>还没有审核记录</p>
              </div>
            </div>
          </div>
        </aside>
      </div>
    </Transition>
  </Teleport>
</template>

<script setup>
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import Icon from './Icon.vue'
import StatusBadge from './StatusBadge.vue'
import { fetchRecords, fetchTasks, manualReview, requeueReview } from '../api/review'
import { fetchPlayback, republishVideo, takedownVideo } from '../api/videos'
import { fetchTags, fetchVideoTags } from '../api/tags'
import { SEVERITY_LABELS, groupLabel, groupTags } from '../utils/tagGroups'
import { buildCategoryIndex } from '../utils/categories'
import { formatFullTime, formatSize, formatTime } from '../utils/format'
import { useToast } from '../composables/useToast'

const props = defineProps({
  open: Boolean,
  video: { type: Object, default: null },
  categories: { type: Array, default: () => [] },
})

const emit = defineEmits(['close', 'updated'])

const toast = useToast()
const tasks = ref([])
const records = ref([])
const loading = ref(false)
const requeueing = ref(false)
const actionLoading = ref(false)
const manualResult = ref('PASS')
const manualReason = ref('')
const takedownReason = ref('')
const riskTags = ref([])
const videoTags = ref([])
const selectedRiskTagIds = ref([])
const player = ref(null)
const playbackUrl = ref('')
const playbackLoading = ref(false)
const playbackError = ref('')
const playbackRetried = ref(false)
const playbackExpiresAt = ref(0)
const pendingResume = ref(null)
const actualDuration = ref(0)
const resolution = ref('')
let playbackTimer = null
let playbackRefreshing = false

const riskGroups = computed(() => groupTags(riskTags.value, 'RISK'))
const machineRecord = computed(() =>
  [...records.value].reverse().find((record) => record.reviewType === 'AUTO'),
)
const displayDuration = computed(() => {
  if (actualDuration.value) return `${Math.round(actualDuration.value)}s`
  return props.video?.durationSec ? `${props.video.durationSec}s` : '—'
})
const categoryPath = computed(() => {
  const id = props.video?.categoryId
  if (!id) return '未分类'
  return buildCategoryIndex(props.categories).pathById.get(id) || `#${id}`
})

const canRequeue = computed(() => {
  if (props.video?.status === 'FAILED') return true
  return tasks.value.some((task) => ['PENDING', 'RUNNING', 'FAILED'].includes(task.status))
})

watch(
  () => [props.open, props.video?.id],
  ([open]) => {
    clearPlaybackTimer()
    if (!open || !props.video?.id) return
    manualResult.value = 'PASS'
    manualReason.value = ''
    takedownReason.value = ''
    selectedRiskTagIds.value = []
    playbackUrl.value = ''
    playbackError.value = ''
    playbackRetried.value = false
    playbackExpiresAt.value = 0
    pendingResume.value = null
    actualDuration.value = 0
    resolution.value = ''
    load()
    loadPlayback()
  },
)

async function load() {
  loading.value = true
  try {
    const [taskData, recordData, tagData, riskData] = await Promise.all([
      fetchTasks(props.video.id),
      fetchRecords(props.video.id),
      fetchVideoTags(props.video.id),
      fetchTags('RISK', 1),
    ])
    tasks.value = taskData || []
    records.value = recordData || []
    videoTags.value = tagData || []
    riskTags.value = riskData || []
  } catch (error) {
    toast.error(error.message)
  } finally {
    loading.value = false
  }
}

function clearPlaybackTimer() {
  if (playbackTimer) {
    clearTimeout(playbackTimer)
    playbackTimer = null
  }
}

function schedulePlaybackRefresh(expiresAt) {
  clearPlaybackTimer()
  const remaining = expiresAt - Date.now()
  if (!Number.isFinite(remaining) || remaining <= 0) return
  const advance = Math.min(120000, Math.max(30000, remaining * 0.1))
  const delay = Math.max(30000, remaining - advance)
  playbackTimer = setTimeout(() => refreshPlaybackUrl(), delay)
}

async function refreshPlaybackUrl() {
  if (playbackRefreshing || !props.open || !props.video?.id) return
  playbackRefreshing = true
  const element = player.value
  if (element) {
    pendingResume.value = {
      time: element.currentTime || 0,
      playing: !element.paused,
    }
  }
  try {
    await loadPlayback({ silent: true })
  } finally {
    playbackRefreshing = false
  }
}

async function loadPlayback({ silent = false } = {}) {
  if (!props.video?.id) return
  if (!silent) playbackLoading.value = true
  try {
    const data = await fetchPlayback(props.video.id)
    playbackUrl.value = data?.url || ''
    playbackExpiresAt.value = data?.expiresAt || 0
    playbackError.value = ''
    playbackRetried.value = false
    if (data?.expiresAt) schedulePlaybackRefresh(data.expiresAt)
  } catch (error) {
    if (!silent) {
      playbackError.value = error.message || '播放地址获取失败'
    } else {
      clearPlaybackTimer()
      playbackTimer = setTimeout(() => refreshPlaybackUrl(), 60000)
    }
  } finally {
    if (!silent) playbackLoading.value = false
  }
}

function onMetadata(event) {
  const element = event.target
  actualDuration.value = element.duration || 0
  resolution.value = element.videoWidth ? `${element.videoWidth}×${element.videoHeight}` : ''
  const resume = pendingResume.value
  if (!resume) return
  pendingResume.value = null
  const limit = Number.isFinite(element.duration) && element.duration > 0
    ? Math.max(0, element.duration - 0.2)
    : Number.MAX_SAFE_INTEGER
  if (resume.time > 0) element.currentTime = Math.min(resume.time, limit)
  if (resume.playing) element.play?.().catch(() => {})
}

function onPlaybackError() {
  if (!playbackRetried.value) {
    playbackRetried.value = true
    refreshPlaybackUrl()
    return
  }
  clearPlaybackTimer()
  playbackUrl.value = ''
  playbackError.value = '视频加载失败，请确认 MinIO 可访问或文件格式正确'
}

onBeforeUnmount(() => {
  clearPlaybackTimer()
})

function seekTo(finding) {
  if (!player.value) return
  const limit = Number.isFinite(player.value.duration) && player.value.duration > 0
    ? Math.max(0, player.value.duration - 0.2)
    : Number.MAX_SAFE_INTEGER
  player.value.currentTime = Math.min(finding.startSec || 0, limit)
  player.value.play?.().catch(() => {})
}

function formatRange(start, end) {
  return `${clock(start)}–${clock(end)}`
}

function clock(value) {
  const seconds = Math.max(0, Math.round(value || 0))
  return `${String(Math.floor(seconds / 60)).padStart(2, '0')}:${String(seconds % 60).padStart(2, '0')}`
}

function applyMachineSuggestion() {
  if (manualResult.value !== 'REJECT' || selectedRiskTagIds.value.length) return
  const labels = new Set((machineRecord.value?.findings || []).map((finding) => finding.label))
  const ids = videoTags.value
    .filter((tag) => tag.type === 'RISK' && labels.has(tag.name))
    .map((tag) => tag.id)
  if (ids.length) selectedRiskTagIds.value = ids
}

function toggleRiskTag(id) {
  const next = new Set(selectedRiskTagIds.value)
  if (next.has(id)) next.delete(id)
  else next.add(id)
  selectedRiskTagIds.value = [...next]
}

async function requeue() {
  requeueing.value = true
  try {
    await requeueReview(props.video.id)
    toast.success('已重新投递任务')
    await load()
  } catch (error) {
    toast.error(error.message)
  } finally {
    requeueing.value = false
  }
}

async function submitManual() {
  if (manualResult.value === 'REJECT' && !selectedRiskTagIds.value.length) {
    toast.error('驳回前请选择至少一个风险标签')
    return
  }
  actionLoading.value = true
  try {
    await manualReview(props.video.id, {
      result: manualResult.value,
      reason: manualReason.value,
      riskTagIds: manualResult.value === 'REJECT' ? selectedRiskTagIds.value : [],
    })
    toast.success(manualResult.value === 'PASS' ? '视频已通过复审' : '视频已驳回')
    emit('updated')
  } catch (error) {
    toast.error(error.message)
  } finally {
    actionLoading.value = false
  }
}

async function takedown() {
  actionLoading.value = true
  try {
    await takedownVideo(props.video.id, takedownReason.value)
    toast.success('视频已下架')
    emit('updated')
  } catch (error) {
    toast.error(error.message)
  } finally {
    actionLoading.value = false
  }
}

async function republish() {
  actionLoading.value = true
  try {
    await republishVideo(props.video.id)
    toast.success('视频已重新上架')
    emit('updated')
  } catch (error) {
    toast.error(error.message)
  } finally {
    actionLoading.value = false
  }
}

function typeLabel(type) {
  return type === 'TRANSCODE' ? '转码任务' : '审核任务'
}
</script>
