<template>
  <div class="login-page">
    <section class="login-art">
      <div class="login-brand">
        <div class="brand-mark">FR</div>
        <div class="login-brand-text">
          <strong>Frame Review</strong>
          <span>SHORTVIDEO REVIEW CONSOLE</span>
        </div>
      </div>

      <div class="login-hero">
        <p class="kicker">CONTENT OPERATIONS · 2026</p>
        <h1 class="login-title">
          让每一条<br />
          视频，<em>有据可审。</em>
        </h1>
        <p class="login-sub">
          分片上传、异步转码与审核、分类树缓存与实时统计。一条链路，把内容从上传送到发布。
        </p>
      </div>

      <div class="filmstrip">
        <div
          v-for="i in 12"
          :key="i"
          class="frame"
          :class="{ hot: [3, 7, 11].includes(i) }"
          :style="{ '--i': i }"
          :data-index="String(i).padStart(2, '0')"
        />
      </div>

      <div class="login-footline">
        <span>Upload pipeline</span>
        <span>Review queue</span>
        <span>Live metrics</span>
      </div>
    </section>

    <section class="login-panel">
      <form class="login-card" @submit.prevent="submit">
        <div class="login-card-head">
          <p class="kicker">OPERATOR ACCESS</p>
          <h2>登录控制台</h2>
          <p>使用运营账号进入短视频审核后台。</p>
        </div>

        <div class="login-form">
          <div class="field">
            <label>用户名</label>
            <input v-model="username" autocomplete="username" placeholder="smoke" />
          </div>
          <div class="field">
            <label>密码</label>
            <input
              v-model="password"
              type="password"
              autocomplete="current-password"
              placeholder="••••••"
            />
          </div>

          <p v-if="error" class="form-error">{{ error }}</p>

          <button class="btn primary" type="submit" :disabled="loading" style="width: 100%; height: 46px">
            <span v-if="loading" class="spinner" />
            {{ loading ? '正在进入…' : '进入控制台' }}
          </button>

          <div class="login-hint">
            <Icon name="shield" :size="14" />
            演示账号 smoke / 123456
          </div>
        </div>
      </form>
    </section>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import Icon from '../components/Icon.vue'
import { login } from '../api/auth'
import { useAuth } from '../stores/auth'
import { useToast } from '../composables/useToast'

const router = useRouter()
const route = useRoute()
const auth = useAuth()
const toast = useToast()

const username = ref('smoke')
const password = ref('123456')
const loading = ref(false)
const error = ref('')

async function submit() {
  error.value = ''
  if (!username.value.trim() || !password.value) {
    error.value = '请输入用户名和密码'
    return
  }
  loading.value = true
  try {
    const data = await login({ username: username.value.trim(), password: password.value })
    auth.setSession(data)
    toast.success(`欢迎回来，${data.username}`)
    router.push(route.query.redirect || '/')
  } catch (e) {
    error.value = e.message || '登录失败'
  } finally {
    loading.value = false
  }
}
</script>
