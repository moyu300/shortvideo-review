<template>
  <div class="shell">
    <div v-if="mobileOpen" class="mobile-overlay" @click="mobileOpen = false" />

    <aside class="sidebar" :class="{ open: mobileOpen }">
      <div class="brand">
        <div class="brand-mark">FR</div>
        <div class="brand-text">
          <span class="brand-name">Frame Review</span>
          <span class="brand-sub">SHORTVIDEO OPS</span>
        </div>
      </div>

      <nav class="nav">
        <p class="nav-label">WORKSPACE · 工作台</p>
        <router-link
          v-for="item in nav"
          :key="item.path"
          :to="item.path"
          class="nav-item"
          :class="{ active: isActive(item) }"
          @click="mobileOpen = false"
        >
          <Icon :name="item.icon" :size="17" />
          <span class="nav-text">{{ item.label }}</span>
          <span class="nav-en">{{ item.en }}</span>
        </router-link>
      </nav>

      <div class="sidebar-foot">
        <div class="sidebar-note">
          分片上传 · RabbitMQ 审核流水线 · Redis 预计算
        </div>
        <div class="user-chip">
          <div class="avatar">{{ auth.initials.value }}</div>
          <div class="user-meta">
            <span class="user-name">{{ auth.state.user?.username || 'operator' }}</span>
            <span class="user-role">OPERATOR</span>
          </div>
          <button class="icon-btn bare" type="button" title="退出登录" @click="handleLogout">
            <Icon name="logout" :size="16" />
          </button>
        </div>
      </div>
    </aside>

    <div class="main">
      <header class="topbar">
        <div class="flex gap-12" style="align-items: center">
          <button class="icon-btn mobile-menu" type="button" @click="mobileOpen = true">
            <Icon name="menu" :size="18" />
          </button>
          <div class="topbar-title">
            <p class="kicker">{{ route.meta.kicker }}</p>
            <h1>{{ route.meta.title }}</h1>
          </div>
        </div>
        <div class="topbar-actions">
          <span class="topbar-date">{{ today }}</span>
          <button class="btn primary sm" type="button" @click="quickUpload">
            <Icon name="upload" :size="14" />
            上传视频
          </button>
        </div>
      </header>

      <main class="content">
        <router-view v-slot="{ Component }">
          <Transition name="page" mode="out-in">
            <component :is="Component" />
          </Transition>
        </router-view>
      </main>
    </div>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import Icon from './Icon.vue'
import { useAuth } from '../stores/auth'
import { logout as logoutApi } from '../api/auth'
import { useToast } from '../composables/useToast'

const route = useRoute()
const router = useRouter()
const auth = useAuth()
const toast = useToast()
const mobileOpen = ref(false)

const today = new Intl.DateTimeFormat('zh-CN', {
  year: 'numeric',
  month: '2-digit',
  day: '2-digit',
  weekday: 'short',
}).format(new Date())

const nav = [
  { path: '/', label: '数据概览', en: 'OVERVIEW', icon: 'dashboard' },
  { path: '/videos', label: '视频管理', en: 'VIDEOS', icon: 'film' },
  { path: '/categories', label: '分类管理', en: 'TAXONOMY', icon: 'layers' },
  { path: '/tags', label: '标签管理', en: 'TAGS', icon: 'spark' },
]

function isActive(item) {
  return item.path === '/' ? route.path === '/' : route.path.startsWith(item.path)
}

function quickUpload() {
  router.push({ path: '/videos', query: { upload: '1' } })
}

async function handleLogout() {
  try {
    await logoutApi()
  } catch {
    // token may already be invalid; clear locally anyway
  }
  auth.clearSession()
  toast.info('已安全退出')
  router.push('/login')
}
</script>
