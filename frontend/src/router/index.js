import { createRouter, createWebHistory } from 'vue-router'
import AppShell from '../components/AppShell.vue'
import LoginView from '../views/LoginView.vue'
import DashboardView from '../views/DashboardView.vue'
import VideosView from '../views/VideosView.vue'
import CategoriesView from '../views/CategoriesView.vue'
import TagsView from '../views/TagsView.vue'
import { getStoredToken } from '../stores/auth'

const routes = [
  {
    path: '/login',
    name: 'login',
    component: LoginView,
    meta: { public: true, title: '登录' },
  },
  {
    path: '/',
    component: AppShell,
    children: [
      {
        path: '',
        name: 'dashboard',
        component: DashboardView,
        meta: { title: '数据概览', kicker: 'OVERVIEW' },
      },
      {
        path: 'videos',
        name: 'videos',
        component: VideosView,
        meta: { title: '视频管理', kicker: 'VIDEO LIBRARY' },
      },
      {
        path: 'categories',
        name: 'categories',
        component: CategoriesView,
        meta: { title: '分类管理', kicker: 'TAXONOMY' },
      },
      {
        path: 'tags',
        name: 'tags',
        component: TagsView,
        meta: { title: '标签管理', kicker: 'TAG LIBRARY' },
      },
    ],
  },
  { path: '/:pathMatch(.*)*', redirect: '/' },
]

const router = createRouter({
  history: createWebHistory(),
  routes,
  scrollBehavior: () => ({ top: 0 }),
})

router.beforeEach((to) => {
  if (to.meta.public) {
    if (to.path === '/login' && getStoredToken()) {
      return '/'
    }
    return true
  }
  if (!getStoredToken()) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  return true
})

router.afterEach((to) => {
  document.title = `${to.meta.title || '控制台'} · Frame Review`
})

export default router
