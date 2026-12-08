<template>
  <a-layout-sider
    v-model:collapsed="collapsed"
    collapsible :width="220" :trigger="null"
    theme="light" class="app-sider"
  >
    <!-- Logo -->
    <div class="sider-logo">
      <span class="logo-icon">
        <svg width="24" height="24" viewBox="0 0 24 24" fill="none" xmlns="http://www.w3.org/2000/svg">
          <rect x="3" y="5" width="18" height="14" rx="2" stroke="currentColor" stroke-width="1.5" fill="none"/>
          <path d="M7 9h10M7 13h6M7 17h8" stroke="currentColor" stroke-width="1.2" stroke-linecap="round"/>
        </svg>
      </span>
      <span v-if="!collapsed" class="logo-text">伴生式知识中枢</span>
    </div>

    <!-- 导航 -->
    <a-menu
      v-model:selectedKeys="currentRoute"
      mode="inline"
      class="sider-menu" theme="light"
      @click="nav"
    >
      <a-menu-item key="/ai/chat">
        <MessageOutlined />
        <span>对话工作台</span>
      </a-menu-item>
      <a-menu-divider class="menu-divider" />
      <a-menu-item key="/kb/personal">
        <BookOutlined />
        <span>个人知识库</span>
      </a-menu-item>
      <a-menu-item key="/kb/org">
        <TeamOutlined />
        <span>小组知识库</span>
      </a-menu-item>
      <a-menu-item key="/kb/graph">
        <ApartmentOutlined />
        <span>知识图谱</span>
      </a-menu-item>
      <a-menu-item key="/pool">
        <FolderOutlined />
        <span>自由区</span>
      </a-menu-item>
      <a-menu-item key="/health">
        <HeartOutlined />
        <span>健康状况</span>
      </a-menu-item>
      <a-menu-item key="/plan">
        <CalendarOutlined />
        <span>每日行程</span>
      </a-menu-item>
      <a-menu-item key="/memory">
        <BulbOutlined />
        <span>记忆</span>
      </a-menu-item>
      <a-menu-divider class="menu-divider" />
      <a-menu-item key="/settings">
        <SettingOutlined />
        <span>设置</span>
      </a-menu-item>
      <a-menu-item key="/settings/me">
        <UserOutlined />
        <span>我</span>
      </a-menu-item>
      <a-menu-item key="/settings/prompt">
        <SmileOutlined />
        <span>助手人格</span>
      </a-menu-item>
      <a-menu-item key="/changelog">
        <FileTextOutlined />
        <span>迭代日志</span>
      </a-menu-item>
    </a-menu>

    <!-- 底部用户区 -->
    <div class="sider-footer">
      <div class="divider-line"></div>
      <div class="user-area" @click="logout">
        <a-avatar size="small" class="user-avatar">A</a-avatar>
        <span v-if="!collapsed" class="user-name">退出登录</span>
      </div>
    </div>
  </a-layout-sider>
</template>

<script setup>
import { ref, computed, watch } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import {
  MessageOutlined, EditOutlined, BookOutlined,
  TeamOutlined, ApartmentOutlined, SettingOutlined, FileTextOutlined, SmileOutlined, UserOutlined,
  HeartOutlined,
  CalendarOutlined,
  BulbOutlined, FolderOutlined
} from '@ant-design/icons-vue'

const props = defineProps({ collapsed: Boolean })
const emit = defineEmits(['update:collapsed'])
const router = useRouter()
const route = useRoute()

const collapsed = ref(props.collapsed)
watch(() => props.collapsed, (v) => { collapsed.value = v })
watch(collapsed, (v) => emit('update:collapsed', v))

const currentRoute = ref([route.path])

watch(() => route.path, (p) => { currentRoute.value = [p] })

function nav({ key }) {
  if (key !== route.path) router.push(key)
}
function logout() {
  localStorage.removeItem('token')
  localStorage.removeItem('userId')
  router.push('/login')
}
</script>

<style scoped>
.app-sider {
  background: var(--sidebar-bg) !important;
  display: flex;
  flex-direction: column;
  position: fixed !important;
  left: 0;
  top: 0;
  bottom: 0;
  z-index: 100;
  transition: var(--transition);
  border-right: var(--border-width) solid var(--border-color);
}
.app-sider :deep(.ant-layout-sider-children) {
  display: flex;
  flex-direction: column;
}

/* Logo */
.sider-logo {
  height: 48px;
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 0 var(--space-md);
  border-bottom: var(--border-width) solid var(--border-color);
}
.logo-icon {
  font-size: 22px;
  line-height: 1;
  color: var(--text-muted);
  display: flex;
  align-items: center;
}
.logo-icon svg { color: var(--primary); }
.logo-text {
  color: var(--text-primary);
  font-size: 15px;
  font-weight: 600;
  white-space: nowrap;
  letter-spacing: 0;
}

/* 菜单 */
.sider-menu {
  flex: 1;
  background: transparent !important;
  border-right: 0 !important;
  padding: var(--space-xs);
}
.sider-menu :deep(.ant-menu-item) {
  border-radius: var(--border-radius-sm) !important;
  margin-bottom: 2px !important;
  padding-left: 16px !important;
  height: 38px !important;
  line-height: 38px !important;
  color: var(--sidebar-text) !important;
  font-size: var(--text-base);
  font-weight: 500;
  transition: var(--transition-fast) !important;
}
.sider-menu :deep(.ant-menu-item:hover) {
  color: var(--sidebar-active-text) !important;
  background: var(--sidebar-active-bg) !important;
}
.sider-menu :deep(.ant-menu-item-selected) {
  color: var(--sidebar-active-text) !important;
  background: transparent !important;
  font-weight: 600;
}
.sider-menu :deep(.ant-menu-item-selected)::before {
  content: '';
  position: absolute;
  left: 0;
  top: 7px;
  bottom: 7px;
  width: 3px;
  background: var(--primary);
  border-radius: 2px;
}
.sider-menu :deep(.ant-menu-item-selected:hover) {
  background: var(--sidebar-active-bg) !important;
}
.sider-menu :deep(.ant-menu-item-active) {
  background: var(--sidebar-active-bg) !important;
}

.menu-divider {
  background: var(--border-color) !important;
  margin: var(--space-xs) 16px !important;
  min-width: auto !important;
}

.menu-emoji-icon { font-size: 15px; }

/* 底部 */
.sider-footer {
  padding: 0 var(--space-xs) var(--space-sm);
  border-top: 1px solid var(--border-color);
}
.divider-line { display: none; }
.user-area {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 16px;
  margin-top: 4px;
  border-radius: var(--border-radius-sm);
  cursor: pointer;
  color: var(--text-secondary);
  font-size: 12px;
  transition: var(--transition-fast);
}
.user-area:hover {
  color: var(--text-primary);
  background: var(--bg-hover);
}
.user-avatar {
  background: var(--primary) !important;
  font-size: var(--text-xs) !important;
}
.user-name { white-space: nowrap; }
</style>

