<template>
  <a-layout-header class="app-header">
    <div class="header-left">
      <MenuUnfoldOutlined v-if="collapsed" @click="$emit('toggle')" class="trigger" />
      <MenuFoldOutlined v-else @click="$emit('toggle')" class="trigger" />
      <span class="header-breadcrumb">{{ breadcrumb }}</span>
    </div>
    <div class="header-right"></div>
  </a-layout-header>
</template>

<script setup>
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import { MenuUnfoldOutlined, MenuFoldOutlined } from '@ant-design/icons-vue'

const props = defineProps({ collapsed: Boolean })
defineEmits(['toggle'])

const route = useRoute()

const breadcrumb = computed(() => {
  const map = {
    '/ai/chat': '对话工作台',
    '/kb/personal': '个人知识库',
    '/kb/org': '小组知识库',
    '/kb/workspaces': '工作区管理',
    '/settings': '设置',
    '/changelog': '迭代日志'
  }
  const base = route.path.replace(/\/\d+$/, '')
  return map[base] || map[route.path] || ''
})
</script>

<style scoped>
.app-header {
  background: var(--bg-card) !important;
  padding: 0 var(--space-lg) !important;
  display: flex;
  align-items: center;
  justify-content: space-between;
  height: 48px;
  line-height: 48px;
  border-bottom: 1px solid var(--border-color);
  position: sticky;
  top: 0;
  z-index: 50;
}
.header-left {
  display: flex;
  align-items: center;
  gap: var(--space-sm);
}
.trigger {
  font-size: 16px;
  cursor: pointer;
  color: var(--text-secondary);
  transition: var(--transition-fast);
}
.trigger:hover { color: var(--primary); }
.header-breadcrumb {
  font-size: var(--text-sm);
  color: var(--text-secondary);
  font-weight: 500;
}
.header-right {
  display: flex;
  align-items: center;
  gap: var(--space-sm);
}
</style>
