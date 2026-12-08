<template>
  <div class="login-page">
    <div class="login-container">
      <div class="login-brand">
        <span class="login-icon">🧠</span>
        <h1 class="login-title">伴生式知识中枢</h1>
        <p class="login-subtitle">对话 · 沉淀 · 复用</p>
      </div>
      <div class="login-card">
        <a-form layout="vertical">
          <a-form-item label="用户名">
            <a-input v-model:value="username" placeholder="admin" size="large" />
          </a-form-item>
          <a-form-item label="密码">
            <a-input-password v-model:value="password" placeholder="admin123"
              size="large" @pressEnter.prevent="login" />
          </a-form-item>
          <a-form-item style="margin-bottom: 0">
            <a-button type="primary" block :loading="loading" @click="login" size="large">
              登录
            </a-button>
          </a-form-item>
        </a-form>
        <div v-if="error" class="login-error">{{ error }}</div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { login as loginApi } from '../api/auth'

const router = useRouter()
const username = ref('')
const password = ref('')
const loading = ref(false)
const error = ref('')

async function login() {
  if (!username.value || !password.value) return
  loading.value = true
  error.value = ''
  try {
    const data = await loginApi(username.value, password.value)
    if (!data || !data.token) {
      throw new Error('登录响应异常，未收到 token')
    }
    localStorage.removeItem('token')
    localStorage.removeItem('userId')
    localStorage.setItem('token', data.token)
    localStorage.setItem('userId', String(data.userId))

    // LLM 配置由后端启动时从数据库解密加载（DataInitializer），前端不再回传明文 key 重载
    router.push('/ai/chat')
  } catch (e) {
    error.value = e.message || '登录失败'
  }
  loading.value = false
}
</script>

<style scoped>
.login-page {
  display: flex;
  justify-content: center;
  align-items: center;
  min-height: 100vh;
  background: var(--bg-page);
}
.login-container {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: var(--space-xl);
  width: 380px;
}
.login-brand {
  text-align: center;
}
.login-icon {
  font-size: 48px;
  display: block;
  margin-bottom: var(--space-md);
}
.login-title {
  font-size: 24px;
  font-weight: 700;
  color: var(--text-primary);
  margin: 0 0 var(--space-xs);
  letter-spacing: -0.5px;
}
.login-subtitle {
  font-size: var(--text-sm);
  color: var(--text-muted);
  margin: 0;
}
.login-card {
  width: 100%;
  background: var(--bg-card);
  border: 1px solid var(--border-color);
  border-radius: var(--border-radius-lg);
  padding: var(--space-xl);
}
.login-error {
  text-align: center;
  color: var(--color-error);
  font-size: var(--text-sm);
  margin-top: var(--space-md);
}
</style>
