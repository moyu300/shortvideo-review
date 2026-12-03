<template>
  <div>
    <div class="page-head">
      <div>
        <p class="kicker">REAL-TIME PULSE · 实时脉搏</p>
        <h2>今天的内容正在流动</h2>
      </div>
      <div class="page-actions">
        <input v-model="date" class="date-input" type="date" @change="load" />
        <span class="source-chip">
          <span class="status-dot" />
          {{ overview?.source || '—' }}
        </span>
        <button class="btn ghost sm" type="button" :disabled="loading" @click="load">
          <Icon name="refresh" :size="14" />
          刷新
        </button>
        <button class="btn ghost sm" type="button" :disabled="flushing" @click="flush">
          <Icon name="check" :size="14" />
          手动落库
        </button>
      </div>
    </div>

    <div class="kpi-grid stagger">
      <article
        v-for="(kpi, index) in kpis"
        :key="kpi.label"
        class="kpi"
        :class="kpi.tone"
        :style="{ '--i': index }"
      >
        <div class="kpi-label">
          <span>{{ kpi.label }}</span>
          <Icon :name="kpi.icon" :size="15" />
        </div>
        <div class="kpi-value">{{ kpi.value }}</div>
        <div class="kpi-note">{{ kpi.note }}</div>
        <div class="kpi-spark"><span :style="{ width: `${kpi.width}%` }" /></div>
      </article>
    </div>

    <div class="dashboard-grid">
      <section class="card panel">
        <div class="panel-head">
          <div>
            <p class="kicker">CATEGORY MIX</p>
            <h3>分类上传分布</h3>
          </div>
          <span class="source-chip">{{ date }}</span>
        </div>
        <div v-if="categoryStats.length" class="bar-list">
          <div v-for="item in categoryStats" :key="item.categoryId" class="bar-row">
            <span class="bar-label">{{ categoryName(item.categoryId) }}</span>
            <div class="bar-track">
              <div class="bar-fill" :style="{ width: barWidth(item.uploadCount) }" />
            </div>
            <span class="bar-value">{{ item.uploadCount }}</span>
          </div>
        </div>
        <div v-else class="empty-state">
          <div class="empty-icon"><Icon name="layers" :size="22" /></div>
          <h4>这一天还没有分类数据</h4>
          <p>上传视频并按分类入库后，这里会出现分布。</p>
        </div>
      </section>

      <section class="card panel">
        <div class="panel-head">
          <div>
            <p class="kicker">7-DAY TREND</p>
            <h3>通过 / 驳回</h3>
          </div>
          <div class="legend">
            <span><i style="background: var(--green)" />通过</span>
            <span><i style="background: var(--red)" />驳回</span>
          </div>
        </div>
        <div class="trend">
          <div v-for="day in trend" :key="day.date" class="trend-col">
            <div class="trend-stack">
              <div
                class="trend-seg pass"
                :style="{ height: segHeight(day.passCount) }"
                :title="`通过 ${day.passCount}`"
              />
              <div
                class="trend-seg reject"
                :style="{ height: segHeight(day.rejectCount) }"
                :title="`驳回 ${day.rejectCount}`"
              />
            </div>
            <span class="trend-label">{{ shortDate(day.date) }}</span>
          </div>
        </div>
      </section>
    </div>

    <section class="card table-card">
      <div class="panel-head" style="padding: 22px 22px 0; margin-bottom: 0">
        <div>
          <p class="kicker">LATEST INGEST</p>
          <h3>最近视频</h3>
        </div>
        <router-link class="btn ghost sm" to="/videos">
          查看全部
          <Icon name="arrowRight" :size="14" />
        </router-link>
      </div>
      <div class="table-scroll">
        <table class="data">
          <thead>
            <tr>
              <th>视频</th>
              <th>分类</th>
              <th>大小</th>
              <th>状态</th>
              <th>创建时间</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="video in recentVideos" :key="video.id">
              <td>
                <div class="cell-title">
                  <strong>{{ video.title }}</strong>
                  <span>{{ video.fileName }}</span>
                </div>
              </td>
              <td>{{ categoryName(video.categoryId) }}</td>
              <td class="mono">{{ formatSize(video.sizeBytes) }}</td>
              <td><StatusBadge :status="video.status" /></td>
              <td class="mono">{{ formatTime(video.createTime) }}</td>
            </tr>
            <tr v-if="!recentVideos.length">
              <td colspan="5">
                <div class="empty-state">
                  <div class="empty-icon"><Icon name="film" :size="22" /></div>
                  <h4>还没有视频</h4>
                  <p>从视频管理页上传第一条内容。</p>
                </div>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import Icon from '../components/Icon.vue'
import StatusBadge from '../components/StatusBadge.vue'
import { fetchCategoryStats, fetchOverview, fetchTrend, flushStats } from '../api/stats'
import { fetchCategories } from '../api/categories'
import { pageVideos } from '../api/videos'
import { buildCategoryIndex } from '../utils/categories'
import { addDays, clampPercent, formatSize, formatTime, isoDate, shortDate } from '../utils/format'
import { useToast } from '../composables/useToast'

const toast = useToast()
const date = ref(isoDate())
const overview = ref(null)
const categoryStats = ref([])
const trend = ref([])
const recentVideos = ref([])
const categories = ref([])
const loading = ref(false)
const flushing = ref(false)

const categoryIndex = computed(() => buildCategoryIndex(categories.value))
const maxCategoryUpload = computed(() =>
  Math.max(1, ...categoryStats.value.map((item) => item.uploadCount)),
)
const maxTrend = computed(() =>
  Math.max(1, ...trend.value.map((item) => Math.max(item.uploadCount, item.passCount + item.rejectCount))),
)

const kpis = computed(() => {
  const data = overview.value || { uploadCount: 0, passCount: 0, rejectCount: 0 }
  const reviewed = data.passCount + data.rejectCount
  const rate = reviewed ? Math.round((data.passCount / reviewed) * 100) : 0
  return [
    {
      label: '上传',
      value: data.uploadCount,
      note: '当日入库视频',
      icon: 'upload',
      tone: 'accent',
      width: 100,
    },
    {
      label: '通过',
      value: data.passCount,
      note: '自动审核通过',
      icon: 'check',
      tone: 'good',
      width: clampPercent(data.passCount, Math.max(1, data.uploadCount)),
    },
    {
      label: '驳回',
      value: data.rejectCount,
      note: '命中违规规则',
      icon: 'alert',
      tone: 'bad',
      width: clampPercent(data.rejectCount, Math.max(1, data.uploadCount)),
    },
    {
      label: '通过率',
      value: `${rate}%`,
      note: '通过 / 已审核',
      icon: 'chart',
      tone: '',
      width: rate,
    },
  ]
})

function categoryName(id) {
  if (id == null || id === 0) return '未分类'
  return categoryIndex.value.pathById.get(id) || `#${id}`
}

function barWidth(count) {
  return `${clampPercent(count, maxCategoryUpload.value)}%`
}

function segHeight(value) {
  return `${Math.max(2, clampPercent(value, maxTrend.value))}%`
}

async function load() {
  loading.value = true
  try {
    const start = addDays(date.value, -6)
    const [overviewData, categoryData, trendData, page, categoryList] = await Promise.all([
      fetchOverview(date.value),
      fetchCategoryStats(date.value),
      fetchTrend(start, date.value),
      pageVideos({ pageNum: 1, pageSize: 5 }),
      fetchCategories(),
    ])
    overview.value = overviewData
    categoryStats.value = categoryData || []
    categories.value = categoryList || []
    recentVideos.value = page?.records || []

    const byDate = new Map((trendData || []).map((item) => [item.date, item]))
    trend.value = Array.from({ length: 7 }, (_, index) => {
      const day = addDays(start, index)
      return byDate.get(day) || { date: day, uploadCount: 0, passCount: 0, rejectCount: 0 }
    })
  } catch (error) {
    toast.error(error.message)
  } finally {
    loading.value = false
  }
}

async function flush() {
  flushing.value = true
  try {
    await flushStats()
    toast.success('统计已落库')
    await load()
  } catch (error) {
    toast.error(error.message)
  } finally {
    flushing.value = false
  }
}

onMounted(load)
</script>
