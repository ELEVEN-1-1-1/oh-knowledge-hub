import { createRouter, createWebHashHistory } from 'vue-router'

const routes = [
  {
    path: '/login',
    name: 'Login',
    component: () => import('../views/LoginView.vue')
  },
  {
    path: '/',
    redirect: '/ai/chat'
  },
  {
    path: '/ai/chat',
    name: 'Chat',
    component: () => import('../views/ChatView.vue')
  },
  {
    path: '/kb/personal',
    name: 'PersonalKb',
    component: () => import('../views/PersonalKbView.vue')
  },
  {
    path: '/pool',
    name: 'Pool',
    component: () => import('../views/PoolView.vue')
  },
  {
    path: '/kb/personal/:id',
    name: 'DocDetail',
    component: () => import('../views/DocDetailView.vue')
  },
  {
    path: '/kb/org',
    name: 'OrgKb',
    component: () => import('../views/OrgKbView.vue')
  },
  {
    path: '/kb/graph',
    name: 'Graph',
    component: () => import('../views/GraphView.vue'),
    meta: { title: '知识图谱' }
  },
  {
    path: '/health',
    name: 'Health',
    component: () => import('../views/HealthView.vue')
  },
  {
    path: '/plan',
    name: 'DailyPlan',
    component: () => import('../views/DailyPlanView.vue')
  },
  {
    path: '/memory',
    name: 'Memory',
    component: () => import('../views/MemoryView.vue')
  },
  {
    path: '/changelog',
    name: 'Changelog',
    component: () => import('../views/ChangelogView.vue')
  },
  {
    path: '/settings',
    name: 'Settings',
    component: () => import('../views/SettingsView.vue')
  },
  {
    path: '/settings/me',
    name: 'ProfileSettings',
    component: () => import('../views/ProfileSettingsView.vue')
  },
  {
    path: '/settings/prompt',
    name: 'PromptSettings',
    component: () => import('../views/PromptSettingsView.vue')
  }
]

const router = createRouter({
  history: createWebHashHistory(),
  routes
})

// 路由守卫：未登录跳转登录页
router.beforeEach((to, from, next) => {
  const token = localStorage.getItem('token')
  if (to.path !== '/login' && !token) {
    next('/login')
  } else {
    next()
  }
})

export default router

