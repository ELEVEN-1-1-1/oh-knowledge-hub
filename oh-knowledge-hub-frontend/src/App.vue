<template>
  <div v-if="showSplash" class="splash-overlay">
    <div class="manga-panels" :class="{ exit: splashExiting }">
      <div class="panel p1">
        <div class="panel-border"></div>
        <div class="panel-content">
          <svg viewBox="0 0 200 280" class="panel-art">
            <!-- 人物轮廓 -->
            <path d="M100 80 L100 180 M70 100 Q100 60 130 100 M85 120 L65 145 L85 135 M115 120 L135 145 L115 135 M100 180 L85 210 L100 220 L115 210 Z" stroke="#111" stroke-width="2" fill="none"/>
            <circle cx="100" cy="70" r="20" stroke="#111" stroke-width="2" fill="#111"/>
            <!-- 光环 -->
            <circle cx="100" cy="55" r="30" stroke="#333" stroke-width="1" fill="none" stroke-dasharray="4,4"/>
            <text x="100" y="260" text-anchor="middle" font-size="11" fill="#111">起</text>
            <text x="100" y="275" text-anchor="middle" font-size="11" fill="#111">动</text>
          </svg>
        </div>
        <div class="panel-label">伴生式知识中枢</div>
      </div>
      <div class="panel p2">
        <div class="panel-border"></div>
        <div class="panel-content">
          <svg viewBox="0 0 200 280" class="panel-art">
            <rect x="60" y="100" width="80" height="110" rx="3" stroke="#111" stroke-width="2" fill="none"/>
            <line x1="70" y1="120" x2="130" y2="120" stroke="#111" stroke-width="1"/>
            <line x1="70" y1="140" x2="110" y2="140" stroke="#333" stroke-width="0.8"/>
            <line x1="70" y1="155" x2="125" y2="155" stroke="#333" stroke-width="0.8"/>
            <line x1="70" y1="170" x2="100" y2="170" stroke="#333" stroke-width="0.8"/>
            <circle cx="100" cy="50" r="25" stroke="#111" stroke-width="2" fill="none"/>
            <line x1="100" y1="25" x2="100" y2="10" stroke="#111" stroke-width="1"/>
            <circle cx="100" cy="10" r="5" fill="#111"/>
            <!-- 知识星点 -->
            <circle cx="45" cy="80" r="2" fill="#333"/>
            <circle cx="155" cy="70" r="1.5" fill="#555"/>
            <circle cx="35" cy="130" r="1.5" fill="#555"/>
            <circle cx="165" cy="150" r="2" fill="#333"/>
          </svg>
        </div>
        <div class="panel-label">Chili</div>
      </div>
      <div class="panel p3">
        <div class="panel-border"></div>
        <div class="panel-content">
          <div class="speed-lines">
            <span v-for="i in 6" :key="i" class="sl" :style="{ left: (10 + i * 25) + 'px' }"></span>
          </div>
          <div class="sfx">ドン</div>
          <div class="welcome-text">早安</div>
          <div class="welcome-sub">秋水</div>
        </div>
      </div>
    </div>
    <div class="halftone"></div>
  </div>
  <a-layout v-else-if="route.path !== '/login'" class="app-layout">
    <AppSidebar v-model:collapsed="collapsed" />
    <a-layout :style="{ marginLeft: collapsed ? '64px' : '220px', transition: 'margin-left 200ms ease' }">
      <AppHeader :collapsed="collapsed" @toggle="collapsed = !collapsed" />
      <a-layout-content class="app-content">
        <router-view v-if="ready" v-slot="{ Component }">
          <keep-alive :include="['ChatView']">
            <component :is="Component" />
          </keep-alive>
        </router-view>
        <a-spin v-else style="display:block;margin:120px auto" />
      </a-layout-content>
    </a-layout>
  </a-layout>
  <router-view v-else />
</template>

<script setup>
import { ref, watch, onMounted } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import AppSidebar from './components/layout/AppSidebar.vue'
import AppHeader from './components/layout/AppHeader.vue'
const router = useRouter()
const route = useRoute()
const collapsed = ref(false)
const ready = ref(false)
const showSplash = ref(true)
const splashExiting = ref(false)

onMounted(async () => {
  setTimeout(() => {
    splashExiting.value = true
    setTimeout(() => { showSplash.value = false }, 600)
  }, 2500)

  const rawToken = localStorage.getItem('token')
  if (!rawToken || rawToken === 'undefined' || rawToken === 'null') {
    localStorage.removeItem('token')
    localStorage.removeItem('userId')
    ready.value = true
    return
  }
  ready.value = true
})

// 文档详情页自动折叠全局侧边栏（阅读模式腾出空间），离开时恢复用户原状态
const userCollapsed = ref(false)
watch(() => route.path, (path, oldPath) => {
  const isDocDetail = /^\/kb\/personal\/\d+/.test(path)
  const wasDocDetail = /^\/kb\/personal\/\d+/.test(oldPath || '')
  if (isDocDetail && !wasDocDetail) {
    userCollapsed.value = collapsed.value
    collapsed.value = true
  } else if (!isDocDetail && wasDocDetail) {
    collapsed.value = userCollapsed.value
  }
})
</script>

<style scoped>
/* ===== 漫画分镜过场 ===== */
.splash-overlay {
  position: fixed; inset: 0; z-index: 9999;
  background: #fafaf8;
  display: flex; align-items: center; justify-content: center;
}
.manga-panels {
  display: flex; gap: 20px; align-items: center;
  animation: panelsIn 0.8s ease-out;
}
.manga-panels.exit {
  animation: panelsOut 0.5s ease-in forwards;
}
@keyframes panelsIn {
  from { opacity: 0; transform: scale(0.92); filter: blur(4px); }
  to { opacity: 1; transform: scale(1); filter: blur(0); }
}
@keyframes panelsOut {
  from { opacity: 1; transform: scale(1); }
  to { opacity: 0; transform: scale(1.05); }
}

.panel {
  width: 200px; height: 320px; position: relative;
}
.panel-border {
  position: absolute; inset: 0;
  border: 3px solid #1a1a1a;
  border-radius: 2px;
  pointer-events: none;
}
.panel::after {
  content: ''; position: absolute; right: -14px; top: 0; bottom: 0;
  width: 8px; background: repeating-linear-gradient(transparent, transparent 10px, #ddd 10px, #ddd 11px);
}
.panel-content {
  padding: 20px 16px; height: 100%;
  display: flex; flex-direction: column; align-items: center;
}
.panel-art { width: 170px; height: 240px; }
.panel-label {
  margin-top: 8px; font-size: 13px; font-weight: 600;
  color: #1a1a1a; letter-spacing: 2px; text-align: center;
}

.p1 { animation: panelSlide 0.6s 0.1s both; }
.p2 { animation: panelSlide 0.6s 0.3s both; }
.p3 { animation: panelSlide 0.6s 0.5s both; }
@keyframes panelSlide {
  from { opacity: 0; transform: translateY(30px); }
  to { opacity: 1; transform: translateY(0); }
}

.p3 .panel-content { justify-content: center; gap: 12px; }
.speed-lines { position: relative; height: 80px; width: 100%; }
.sl {
  position: absolute; top: 0; width: 2px;
  background: #333; animation: speedLine 0.3s ease-out;
}
.sl:nth-child(1) { height: 60px; }
.sl:nth-child(2) { height: 80px; }
.sl:nth-child(3) { height: 50px; }
.sl:nth-child(4) { height: 70px; }
.sl:nth-child(5) { height: 55px; }
.sl:nth-child(6) { height: 75px; }
@keyframes speedLine {
  from { transform: translateY(-20px); opacity: 0; }
  to { transform: translateY(0); opacity: 1; }
}
.sfx {
  font-size: 32px; font-weight: 900; color: #1a1a1a;
  letter-spacing: 6px; text-shadow: 3px 3px 0 #fff, -3px -3px 0 #fff;
}
.welcome-text { font-size: 20px; font-weight: 700; color: #1a1a1a; }
.welcome-sub { font-size: 14px; color: #555; letter-spacing: 4px; }

.halftone {
  position: absolute; inset: 0; pointer-events: none; opacity: 0.04;
  background-image: radial-gradient(circle, #000 1px, transparent 1px);
  background-size: 8px 8px;
}

/* ===== 原有 ===== */
.app-layout {
  min-height: 100vh;
  background: var(--bg-page);
}
.app-content {
  padding: var(--space-lg);
  min-height: calc(100vh - 48px);
}
</style>
