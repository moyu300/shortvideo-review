<template>
  <div>
    <div class="page-head">
      <div>
        <p class="kicker">VIDEO LIBRARY · 视频库</p>
        <h2>内容入库与审核</h2>
      </div>
      <div class="page-actions">
        <select v-model="statusFilter" class="filter-select" @change="applyFilter">
          <option value="">全部状态</option>
          <option v-for="option in statusOptions" :key="option.value" :value="option.value">
            {{ option.label }}
          </option>
        </select>
        <button class="btn ghost sm" type="button" :disabled="loading" @click="load">
          <Icon name="refresh" :size="14" />
          刷新
        </button>
        <button class="btn primary sm" type="button" @click="openUpload()">
          <Icon name="upload" :size="14" />
          上传视频
        </button>
      </div>
    </div>

    <div v-if="pending" class="resume-banner">
      <Icon name="clock" :size="18" />
      <div class="file-meta">
        <strong>有未完成的上传</strong>
        <span>{{ pending.fileName }} · {{ formatSize(pending.sizeBytes) }}</span>
      </div>
      <button class="btn ghost sm" type="button" @click="discardPending">放弃</button>
      <button class="btn primary sm" type="button" @click="resumeUpload">继续上传</button>
    </div>

    <section class="card table-card">
      <div class="table-scroll">
        <table class="data">
          <thead>
            <tr>
              <th>视频</th>
              <th>分类</th>
              <th>大小</th>
              <th>状态</th>
              <th>创建时间</th>
              <th style="text-align: right">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="video in pageData.records" :key="video.id">
              <td>
                <div class="cell-title">
                  <strong>{{ video.title }}</strong>
                  <span>{{ video.fileName }}</span>
                  <div v-if="video.tags?.length" class="tag-display tight">
                    <span
                      v-for="tag in video.tags"
                      :key="tag.id"
                      class="tag-chip static"
                      :class="tag.type === 'RISK' ? 'tag-chip-risk' : 'tag-chip-content'"
                    >
                      {{ tag.name }}
                    </span>
                  </div>
                </div>
              </td>
              <td>{{ categoryName(video.categoryId) }}</td>
              <td class="mono">{{ formatSize(video.sizeBytes) }}</td>
              <td><StatusBadge :status="video.status" /></td>
              <td class="mono">{{ formatTime(video.createTime) }}</td>
              <td>
                <div class="table-actions">
                  <button class="icon-btn" type="button" title="审核状态" @click="openReview(video)">
                    <Icon name="shield" :size="15" />
                  </button>
                  <button class="icon-btn" type="button" title="复制 objectKey" @click="copyKey(video)">
                    <Icon name="file" :size="15" />
                  </button>
                </div>
              </td>
            </tr>

            <tr v-if="loading && !pageData.records.length">
              <td colspan="6">
                <div class="empty-state">
                  <span class="spinner dark" />
                  <p>正在读取视频库…</p>
                </div>
              </td>
            </tr>
            <tr v-else-if="!pageData.records.length">
              <td colspan="6">
                <div class="empty-state">
                  <div class="empty-icon"><Icon name="film" :size="22" /></div>
                  <h4>还没有视频</h4>
                  <p>点击右上角上传视频，开始走分片上传和审核流水线。</p>
                </div>
              </td>
            </tr>
          </tbody>
        </table>
      </div>

      <div class="pagination">
        <span class="pagination-info">
          TOTAL {{ pageData.total || 0 }} · PAGE {{ pageData.current || 1 }}/{{ pageData.pages || 1 }}
        </span>
        <div class="page-buttons">
          <button class="page-btn" type="button" :disabled="current <= 1" @click="go(current - 1)">
            ←
          </button>
          <button
            v-for="page in pageNumbers"
            :key="page"
            class="page-btn"
            :class="{ active: page === current }"
            type="button"
            @click="go(page)"
          >
            {{ page }}
          </button>
          <button
            class="page-btn"
            type="button"
            :disabled="current >= (pageData.pages || 1)"
            @click="go(current + 1)"
          >
            →
          </button>
        </div>
      </div>
    </section>

    <UploadModal
      :open="uploadOpen"
      :categories="categories"
      :resume="resumeTarget"
      @close="closeUpload"
      @uploaded="onUploaded"
      @pending="onPending"
    />

    <ReviewDrawer
      :open="reviewOpen"
      :video="reviewVideo"
      :categories="categories"
      @close="reviewOpen = false"
      @updated="onReviewUpdated"
    />
  </div>
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import Icon from '../components/Icon.vue'
import StatusBadge from '../components/StatusBadge.vue'
import UploadModal from '../components/UploadModal.vue'
import ReviewDrawer from '../components/ReviewDrawer.vue'
import { abortUpload, pageVideos } from '../api/videos'
import { fetchCategories } from '../api/categories'
import { clearPending, readPending } from '../utils/pendingUpload'
import { buildCategoryIndex } from '../utils/categories'
import { formatSize, formatTime } from '../utils/format'
import { useToast } from '../composables/useToast'

const route = useRoute()
const router = useRouter()
const toast = useToast()

const pageData = ref({ records: [], total: 0, current: 1, pages: 1, size: 10 })
const current = ref(1)
const pageSize = 10
const statusFilter = ref('')
const categories = ref([])
const loading = ref(false)

const uploadOpen = ref(false)
const resumeTarget = ref(null)
const pending = ref(readPending())

const reviewOpen = ref(false)
const reviewVideo = ref(null)

const statusOptions = [
  { value: 'UPLOADING', label: '上传中' },
  { value: 'UPLOADED', label: '待转码' },
  { value: 'TRANSCODING', label: '转码中' },
  { value: 'REVIEWING', label: '审核中' },
  { value: 'PENDING_REVIEW', label: '待复审' },
  { value: 'PUBLISHED', label: '已发布' },
  { value: 'REJECTED', label: '已驳回' },
  { value: 'TAKEN_DOWN', label: '已下架' },
  { value: 'FAILED', label: '失败' },
]

const categoryIndex = computed(() => buildCategoryIndex(categories.value))

const pageNumbers = computed(() => {
  const pages = Math.max(1, pageData.value.pages || 1)
  const start = Math.max(1, Math.min(current.value - 2, pages - 4))
  const end = Math.min(pages, start + 4)
  return Array.from({ length: end - start + 1 }, (_, index) => start + index)
})

function categoryName(id) {
  if (id == null || id === 0) return '未分类'
  return categoryIndex.value.pathById.get(id) || `#${id}`
}

async function load() {
  loading.value = true
  try {
    const [page, categoryList] = await Promise.all([
      pageVideos({
        pageNum: current.value,
        pageSize,
        status: statusFilter.value || undefined,
      }),
      fetchCategories(),
    ])
    pageData.value = page
    categories.value = categoryList || []
  } catch (error) {
    toast.error(error.message)
  } finally {
    loading.value = false
  }
}

function go(page) {
  const pages = Math.max(1, pageData.value.pages || 1)
  if (page < 1 || page > pages) return
  current.value = page
  load()
}

function applyFilter() {
  current.value = 1
  load()
}

function openUpload(resume = null) {
  resumeTarget.value = resume
  uploadOpen.value = true
}

function closeUpload() {
  uploadOpen.value = false
  resumeTarget.value = null
  pending.value = readPending()
}

async function onUploaded() {
  pending.value = readPending()
  await load()
}

function onPending(value) {
  pending.value = value
}

function resumeUpload() {
  if (!pending.value) return
  openUpload(pending.value)
}

async function discardPending() {
  try {
    if (pending.value?.uploadId) await abortUpload(pending.value.uploadId)
  } catch {
    // ignore
  }
  clearPending()
  pending.value = null
  toast.info('已放弃未完成的上传')
  await load()
}

function openReview(video) {
  reviewVideo.value = video
  reviewOpen.value = true
}

function onReviewUpdated() {
  reviewOpen.value = false
  reviewVideo.value = null
  load()
}

async function copyKey(video) {
  try {
    await navigator.clipboard.writeText(video.objectKey)
    toast.success('objectKey 已复制')
  } catch {
    toast.error('复制失败，请手动选择')
  }
}

watch(
  () => route.query.upload,
  (value) => {
    if (value === '1') {
      openUpload()
      router.replace({ path: '/videos' })
    }
  },
)

onMounted(() => {
  load()
  if (route.query.upload === '1') {
    openUpload()
    router.replace({ path: '/videos' })
  }
})
</script>
