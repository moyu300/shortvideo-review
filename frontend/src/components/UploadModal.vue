<template>
  <ModalShell
    :open="open"
    title="上传视频"
    kicker="INGEST PIPELINE"
    width="640px"
    @close="attemptClose"
  >
    <div class="form-grid">
      <div v-if="props.resume && !file" class="resume-banner">
        <Icon name="clock" :size="18" />
        <div class="file-meta">
          <strong>检测到未完成上传</strong>
          <span>{{ props.resume.fileName }} · {{ formatSize(props.resume.sizeBytes) }}</span>
        </div>
      </div>

      <div
        v-if="!file"
        class="dropzone"
        :class="{ dragging: dragOver }"
        @click="pickFile"
        @dragover.prevent="dragOver = true"
        @dragleave.prevent="dragOver = false"
        @drop.prevent="onDrop"
      >
        <Icon name="upload" :size="26" />
        <strong>{{ props.resume ? '重新选择同一个文件以继续' : '拖拽视频到这里，或点击选择' }}</strong>
        <span>{{ props.resume ? `需要匹配：${props.resume.fileName}` : '16MB 分片上传 · 单文件最大 10GB' }}</span>
        <input ref="fileInput" type="file" accept="video/*" @change="onFileChange" />
      </div>

      <div v-else class="file-card">
        <Icon name="file" :size="20" />
        <div class="file-meta">
          <strong>{{ file.name }}</strong>
          <span>{{ formatSize(file.size) }} · {{ file.type || 'application/octet-stream' }}</span>
        </div>
        <button v-if="!busy" class="icon-btn" type="button" @click="clearFile">
          <Icon name="close" :size="15" />
        </button>
      </div>

      <div class="form-row">
        <div class="field">
          <label>标题</label>
          <input v-model="title" :disabled="busy" placeholder="视频标题" />
        </div>
        <div class="field">
          <label>分类</label>
          <select v-model="categoryId" :disabled="busy">
            <option value="">未分类</option>
            <option v-for="item in categoryOptions" :key="item.id" :value="item.id">
              {{ item.path }}
            </option>
          </select>
        </div>
      </div>

      <div v-if="contentTags.length" class="field">
        <label>内容标签 <span class="field-hint">可选，用于检索与运营</span></label>
        <div class="tag-picker">
          <div v-for="group in contentTagGroups" :key="group.code" class="tag-picker-group">
            <span class="tag-picker-label">{{ groupLabel('CONTENT', group.code) }}</span>
            <div class="tag-picker-items">
              <button
                v-for="tag in group.items"
                :key="tag.id"
                class="tag-pick"
                :class="{ active: selectedTagIds.includes(tag.id) }"
                type="button"
                :disabled="busy"
                @click="toggleTag(tag.id)"
              >
                {{ tag.name }}
              </button>
            </div>
          </div>
        </div>
      </div>

      <div v-if="phase !== 'idle'" class="section-stack" style="gap: 12px">
        <div class="progress-track">
          <div class="progress-fill" :style="{ width: `${progress}%` }" />
        </div>
        <div class="progress-meta">
          <span>{{ progressLabel }}</span>
          <span>{{ Math.round(progress) }}%</span>
        </div>
        <div class="steps">
          <div
            class="step"
            :class="{
              active: phase === 'uploading',
              done: ['transcoding', 'reviewing', 'done'].includes(phase),
            }"
          >
            <span class="step-dot">1</span>分片上传
          </div>
          <div
            class="step"
            :class="{
              active: phase === 'transcoding',
              done: ['reviewing', 'done'].includes(phase),
            }"
          >
            <span class="step-dot">2</span>转码
          </div>
          <div class="step" :class="{ active: phase === 'reviewing', done: phase === 'done' }">
            <span class="step-dot">3</span>审核
          </div>
        </div>
      </div>

      <p v-if="error" class="form-error">{{ error }}</p>
      <div v-if="phase === 'done'" class="form-hint">
        <Icon name="check" :size="14" /> {{ doneHint }}
      </div>
      <div v-if="phase === 'error'" class="upload-note">
        <Icon name="alert" :size="14" />
        未完成的上传已保留，重新打开本页可以选择同一个文件继续。
      </div>
    </div>

    <template #footer>
      <button v-if="busy" class="btn danger" type="button" @click="cancelUpload">取消上传</button>
      <button v-else-if="phase === 'done'" class="btn primary" type="button" @click="attemptClose">
        完成
      </button>
      <template v-else>
        <button class="btn ghost" type="button" @click="attemptClose">关闭</button>
        <button
          class="btn primary"
          type="button"
          :disabled="!file || !title.trim() || starting"
          @click="start"
        >
          <span v-if="starting" class="spinner" />
          {{ starting ? '准备中…' : '开始上传' }}
        </button>
      </template>
    </template>
  </ModalShell>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import ModalShell from './ModalShell.vue'
import Icon from './Icon.vue'
import {
  abortUpload,
  completeUpload,
  getUploadSession,
  getVideo,
  initUpload,
  uploadPart,
} from '../api/videos'
import { fetchTags, fetchVideoTags } from '../api/tags'
import { formatSize } from '../utils/format'
import { buildCategoryIndex } from '../utils/categories'
import { groupLabel, groupTags } from '../utils/tagGroups'
import { savePending, clearPending } from '../utils/pendingUpload'
import { useToast } from '../composables/useToast'

const props = defineProps({
  open: Boolean,
  categories: { type: Array, default: () => [] },
  resume: { type: Object, default: null },
})

const emit = defineEmits(['close', 'uploaded', 'pending'])

const UPLOAD_CONCURRENCY = 3

const toast = useToast()
const fileInput = ref(null)
const file = ref(null)
const title = ref('')
const categoryId = ref('')
const dragOver = ref(false)
const phase = ref('idle')
const progress = ref(0)
const uploadedParts = ref([])
const uploadId = ref('')
const videoId = ref(null)
const totalParts = ref(0)
const chunkSize = ref(0)
const error = ref('')
const starting = ref(false)
const sessionActive = ref(false)
const finalStatus = ref('')
const cancelled = ref(false)
const contentTags = ref([])
const selectedTagIds = ref([])

const busy = computed(() => ['uploading', 'transcoding', 'reviewing'].includes(phase.value))
const progressLabel = computed(() => {
  if (phase.value === 'uploading') {
    return `分片 ${uploadedParts.value.length}/${totalParts.value || '?'}`
  }
  if (phase.value === 'transcoding') return '分片已合并，转码中'
  if (phase.value === 'reviewing') return '转码完成，审核中'
  if (phase.value === 'done') return '处理完成'
  return ''
})

const doneHint = computed(() => {
  if (finalStatus.value === 'PENDING_REVIEW') return '视频已入库，等待人工复审。'
  if (finalStatus.value === 'PROCESSING') return '视频已入库，审核仍在进行，可在视频列表查看状态。'
  if (finalStatus.value === 'REJECTED') return '视频已入库，审核结果为驳回。'
  return '视频已入库并完成审核，可以关闭窗口。'
})

const categoryOptions = computed(() => buildCategoryIndex(props.categories).flatOrdered)
const contentTagGroups = computed(() => groupTags(contentTags.value, 'CONTENT'))

watch(
  () => props.open,
  (open) => {
    if (!open) return
    file.value = null
    selectedTagIds.value = []
    loadTagOptions()
    phase.value = 'idle'
    progress.value = 0
    uploadedParts.value = []
    error.value = ''
    starting.value = false
    finalStatus.value = ''
    cancelled.value = false
    sessionActive.value = !!props.resume
    uploadId.value = props.resume?.uploadId || ''
    videoId.value = props.resume?.videoId || null
    totalParts.value = props.resume?.totalParts || 0
    chunkSize.value = props.resume?.chunkSize || 0
    title.value = props.resume?.title || ''
    categoryId.value = props.resume?.categoryId ?? ''
  },
)

async function loadTagOptions() {
  try {
    contentTags.value = (await fetchTags('CONTENT', 1)) || []
    if (props.resume?.videoId) {
      const videoTags = (await fetchVideoTags(props.resume.videoId)) || []
      selectedTagIds.value = videoTags
        .filter((tag) => tag.type === 'CONTENT')
        .map((tag) => tag.id)
    }
  } catch {
    contentTags.value = []
  }
}

function toggleTag(id) {
  if (busy.value) return
  const next = new Set(selectedTagIds.value)
  if (next.has(id)) next.delete(id)
  else next.add(id)
  selectedTagIds.value = [...next]
}

function pickFile() {
  if (busy.value) return
  fileInput.value?.click()
}

function onFileChange(event) {
  const selected = event.target.files?.[0]
  event.target.value = ''
  if (selected) setFile(selected)
}

function onDrop(event) {
  if (busy.value) return
  dragOver.value = false
  const selected = event.dataTransfer?.files?.[0]
  if (selected) setFile(selected)
}

function setFile(selected) {
  error.value = ''
  if (!selected.size) {
    error.value = '文件内容为空'
    return
  }
  if (props.resume) {
    if (selected.name !== props.resume.fileName || selected.size !== props.resume.sizeBytes) {
      error.value = '请选择与断点匹配的同一个文件（名称和大小一致）'
      file.value = null
      return
    }
  }
  file.value = selected
  if (!title.value) title.value = selected.name
}

function clearFile() {
  if (busy.value) return
  file.value = null
}

async function start() {
  if (!file.value || !title.value.trim()) return
  error.value = ''
  cancelled.value = false
  starting.value = true
  phase.value = 'uploading'
  progress.value = 0
  uploadedParts.value = []

  try {
    const selected = file.value
    if (props.resume || sessionActive.value) {
      const activeUploadId = props.resume?.uploadId || uploadId.value
      const session = await getUploadSession(activeUploadId)
      if (session.status !== 'UPLOADING') {
        throw new Error(`上传会话状态不允许继续: ${session.status}`)
      }
      uploadId.value = session.uploadId
      videoId.value = session.videoId
      chunkSize.value = session.chunkSize
      totalParts.value = session.totalParts
      uploadedParts.value = (session.uploadedParts || []).map((part) => part.partNumber)
      sessionActive.value = true
    } else {
      const durationSec = await readDuration(selected)
      const init = await initUpload({
        fileName: selected.name,
        sizeBytes: selected.size,
        contentType: selected.type || 'application/octet-stream',
        title: title.value.trim(),
        categoryId: categoryId.value === '' ? null : Number(categoryId.value),
        durationSec,
        tagIds: selectedTagIds.value,
      })
      uploadId.value = init.uploadId
      videoId.value = init.videoId
      chunkSize.value = init.chunkSize
      totalParts.value = init.totalParts
      uploadedParts.value = []
      sessionActive.value = true
    }

    const pending = {
      uploadId: uploadId.value,
      videoId: videoId.value,
      fileName: selected.name,
      sizeBytes: selected.size,
      title: title.value.trim(),
      categoryId: categoryId.value === '' ? null : Number(categoryId.value),
      chunkSize: chunkSize.value,
      totalParts: totalParts.value,
      createdAt: Date.now(),
    }
    savePending(pending)
    emit('pending', pending)

    const done = new Set(uploadedParts.value)
    const pendingParts = []
    for (let part = 1; part <= totalParts.value; part += 1) {
      if (!done.has(part)) pendingParts.push(part)
    }
    uploadedParts.value = [...done].sort((a, b) => a - b)
    progress.value = (done.size / totalParts.value) * 100

    let cursor = 0
    const uploadWorker = async () => {
      while (true) {
        if (cancelled.value) return
        const index = cursor
        cursor += 1
        if (index >= pendingParts.length) return
        const part = pendingParts[index]
        const startByte = (part - 1) * chunkSize.value
        const blob = selected.slice(startByte, Math.min(startByte + chunkSize.value, selected.size))
        await uploadWithRetry(part, blob)
        done.add(part)
        uploadedParts.value = [...done].sort((a, b) => a - b)
        progress.value = (done.size / totalParts.value) * 100
      }
    }
    const workers = Math.min(UPLOAD_CONCURRENCY, pendingParts.length)
    await Promise.all(Array.from({ length: workers }, () => uploadWorker()))
    if (cancelled.value) return

    await completeUpload(uploadId.value)
    phase.value = 'transcoding'
    progress.value = 100

    for (let attempt = 0; attempt < 40; attempt += 1) {
      const video = await getVideo(videoId.value)
      if (['PENDING_REVIEW', 'PUBLISHED', 'REJECTED', 'FAILED'].includes(video.status)) {
        clearPending()
        finalStatus.value = video.status
        if (video.status === 'PENDING_REVIEW') {
          phase.value = 'done'
          emit('uploaded', video)
          toast.info('上传完成，等待人工复审')
          return
        }
        phase.value = video.status === 'FAILED' ? 'error' : 'done'
        if (video.status === 'FAILED') {
          error.value = '审核流水线失败，可在视频列表重新入队'
        }
        emit('uploaded', video)
        toast.success(
          video.status === 'PUBLISHED'
            ? '视频已发布'
            : video.status === 'REJECTED'
              ? '视频被驳回'
              : '视频处理失败',
        )
        return
      }
      phase.value = video.status === 'TRANSCODING' ? 'transcoding' : 'reviewing'
      await sleep(1500)
    }

    clearPending()
    finalStatus.value = 'PROCESSING'
    phase.value = 'done'
    emit('uploaded', { id: videoId.value })
    toast.info('上传完成，审核仍在进行，可在视频列表查看状态')
  } catch (e) {
    if (cancelled.value) return
    phase.value = 'error'
    error.value = e.message || '上传失败'
    toast.error(error.value)
  } finally {
    starting.value = false
  }
}

async function uploadWithRetry(part, blob) {
  let lastError
  for (let attempt = 1; attempt <= 3; attempt += 1) {
    try {
      const parts = await uploadPart(uploadId.value, part, blob)
      if (Array.isArray(parts)) {
        uploadedParts.value = parts.map((item) => item.partNumber)
      }
      return
    } catch (e) {
      lastError = e
      if (attempt < 3) await sleep(600 * attempt)
    }
  }
  throw lastError
}

async function cancelUpload() {
  if (!busy.value) return
  cancelled.value = true
  try {
    if (uploadId.value) await abortUpload(uploadId.value)
  } catch {
    // ignore
  }
  clearPending()
  sessionActive.value = false
  phase.value = 'idle'
  progress.value = 0
  uploadedParts.value = []
  file.value = null
  emit('close')
  toast.info('已取消上传')
}

function attemptClose() {
  if (busy.value) {
    toast.info('正在上传，先取消或等待完成')
    return
  }
  emit('close')
}

function readDuration(file) {
  return new Promise((resolve) => {
    const url = URL.createObjectURL(file)
    const video = document.createElement('video')
    let done = false
    const finish = (duration) => {
      if (done) return
      done = true
      clearTimeout(timer)
      URL.revokeObjectURL(url)
      resolve(duration)
    }
    const timer = setTimeout(() => finish(null), 3000)
    video.preload = 'metadata'
    video.onloadedmetadata = () => {
      const duration = Number.isFinite(video.duration) ? Math.round(video.duration) : null
      finish(duration && duration > 0 ? duration : null)
    }
    video.onerror = () => finish(null)
    video.src = url
  })
}

function sleep(ms) {
  return new Promise((resolve) => setTimeout(resolve, ms))
}
</script>
