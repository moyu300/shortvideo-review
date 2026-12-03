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
                  <strong class="mono">{{ video.durationSec ? `${video.durationSec}s` : '—' }}</strong>
                </div>
                <div class="summary-item" style="grid-column: 1 / -1">
                  <span>Object Key</span>
                  <strong class="mono" style="font-size: 10px">{{ video.objectKey }}</strong>
                </div>
              </div>
            </div>

            <div v-if="video?.status === 'PENDING_REVIEW'" class="drawer-section">
              <div class="drawer-section-title">
                <h3>人工复审</h3>
                <span class="kicker">MANUAL REVIEW</span>
              </div>
              <div class="form-grid">
                <div class="field">
                  <label>审核结论</label>
                  <select v-model="manualResult">
                    <option value="PASS">通过并发布</option>
                    <option value="REJECT">驳回</option>
                  </select>
                </div>
                <div class="field">
                  <label>审核意见</label>
                  <input v-model="manualReason" placeholder="可选，例如：内容正常 / 命中违规点" />
                </div>
                <button class="btn primary" type="button" :disabled="actionLoading" @click="submitManual">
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
import { computed, ref, watch } from 'vue'
import Icon from './Icon.vue'
import StatusBadge from './StatusBadge.vue'
import { fetchRecords, fetchTasks, manualReview, requeueReview } from '../api/review'
import { republishVideo, takedownVideo } from '../api/videos'
import { formatFullTime, formatSize, formatTime } from '../utils/format'
import { useToast } from '../composables/useToast'

const props = defineProps({
  open: Boolean,
  video: { type: Object, default: null },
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

const canRequeue = computed(() => {
  if (props.video?.status === 'FAILED') return true
  return tasks.value.some((task) => ['PENDING', 'RUNNING', 'FAILED'].includes(task.status))
})

watch(
  () => [props.open, props.video?.id],
  ([open]) => {
    if (open && props.video?.id) {
      manualResult.value = 'PASS'
      manualReason.value = ''
      takedownReason.value = ''
      load()
    }
  },
)

async function load() {
  loading.value = true
  try {
    const [taskData, recordData] = await Promise.all([
      fetchTasks(props.video.id),
      fetchRecords(props.video.id),
    ])
    tasks.value = taskData || []
    records.value = recordData || []
  } catch (error) {
    toast.error(error.message)
  } finally {
    loading.value = false
  }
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
  actionLoading.value = true
  try {
    await manualReview(props.video.id, {
      result: manualResult.value,
      reason: manualReason.value,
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
