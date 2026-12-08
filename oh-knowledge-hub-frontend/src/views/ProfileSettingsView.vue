<template>
  <div class="profile-settings">
    <h2>我</h2>

    <div class="field">
      <label>名字</label>
      <p class="desc">Ta 怎么称呼你</p>
      <a-input v-model:value="profileData.name" placeholder="你的名字" @change="onChange" />
    </div>

    <div class="field">
      <label>用户档案</label>
      <p class="desc">让助手了解你：兴趣、习惯、偏好等，会注入到系统提示词中</p>
      <a-textarea
        v-model:value="profileData.profile"
        :rows="10"
        placeholder="比如：软件工程学生，喜欢 Rust 和 AI..."
        @change="onChange"
      />
    </div>

    <div class="actions">
      <a-button type="primary" @click="save" :loading="saving">保存</a-button>
      <span class="hint">{{ saveStatus }}</span>
    </div>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import request from '@/api/request'

const profileData = reactive({ name: '', profile: '' })
const saving = ref(false)
const saveStatus = ref('')

let saveTimer = null
const userId = ref(1)

onMounted(async () => {
  try {
    const res = await request.get(`/config/profile?userId=${userId.value}`)
    if (res) {
      profileData.name = res.name || ''
      profileData.profile = res.profile || ''
    }
  } catch (e) {
    console.error('Failed to load profile', e)
  }
})

function onChange() {
  saveStatus.value = '未保存'
  clearTimeout(saveTimer)
  saveTimer = setTimeout(() => save(), 2000)
}

async function save() {
  saving.value = true
  try {
    await request.put(`/config/profile?userId=${userId.value}`, {
      name: profileData.name,
      profile: profileData.profile,
    })
    saveStatus.value = '已保存'
  } catch (e) {
    saveStatus.value = '保存失败'
  } finally {
    saving.value = false
  }
}
</script>

<style scoped>
.profile-settings {
  max-width: 520px;
  margin: 0 auto;
  padding: 24px;
}
h2 {
  margin: 0 0 24px;
  font-size: 18px;
}
.field {
  margin-bottom: 24px;
}
label {
  font-weight: 600;
  display: block;
  margin-bottom: 4px;
}
.desc {
  font-size: 13px;
  color: #888;
  margin: 0 0 8px;
}
.actions {
  display: flex;
  align-items: center;
  gap: 16px;
}
.hint {
  font-size: 13px;
  color: #999;
}
</style>
