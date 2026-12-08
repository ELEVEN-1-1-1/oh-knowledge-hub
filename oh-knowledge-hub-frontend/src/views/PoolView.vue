<template>
  <div class="pool-view">
    <!-- 左侧文件列表 -->
    <div class="pool-sidebar">
      <div class="pool-sidebar-header">
        <span class="pool-title">自由区</span>
        <a-button type="primary" size="small" @click="showNewFile = true">新建</a-button>
      </div>
      <div class="pool-search">
        <a-input v-model:value="searchKeyword" placeholder="搜索文件..." allow-clear @pressEnter="doSearch" @change="onSearchChange">
          <template #prefix><SearchOutlined /></template>
        </a-input>
      </div>
      <div class="pool-file-list">
        <div v-if="files.length === 0" class="pool-empty">暂无文件</div>
        <div v-for="f in files" :key="f.name"
          class="pool-file-item" :class="{ active: currentFile === f.name }"
          @click="openFile(f.name)">
          <FileOutlined class="pool-file-icon" />
          <span class="pool-file-name">{{ f.name }}</span>
        </div>
      </div>
      <div class="pool-stats">{{ files.length }} 个文件</div>
    </div>

    <!-- 右侧预览区 -->
    <div class="pool-main">
      <template v-if="currentFile && fileContent !== null">
        <div class="pool-toolbar">
          <span class="pool-current-file">{{ currentFile }}</span>
          <div class="pool-toolbar-actions">
            <a-button v-if="!editing" @click="editing = true" size="small">编辑</a-button>
            <template v-if="editing">
              <a-button @click="editing = false" size="small">取消</a-button>
              <a-button type="primary" @click="saveFile" :loading="saving" size="small">保存</a-button>
            </template>
            <a-button type="primary" ghost @click="showImportModal = true" size="small">纳入成品库</a-button>
          </div>
        </div>
        <textarea v-if="editing" class="pool-editor" v-model="editContent"></textarea>
        <div v-else class="pool-content" v-html="renderedContent"></div>
      </template>
      <div v-else class="pool-placeholder">
        选择一个文件查看内容
      </div>
    </div>

    <!-- 新建文件弹窗 -->
    <a-modal v-model:open="showNewFile" title="新建文件" @ok="createFile" width="400px">
      <a-input v-model:value="newFileName" placeholder="文件名 (自动加 .md)" addon-after=".md" />
    </a-modal>

    <!-- 导入弹窗 -->
    <a-modal v-model:open="showImportModal" title="纳入成品库" @ok="doImport" width="480px" :confirmLoading="importing">
      <a-form layout="vertical">
        <a-form-item label="标题">
          <a-input v-model:value="importTitle" :placeholder="currentFile?.replace('.md','')" />
        </a-form-item>
        <a-form-item label="分类">
          <a-select v-model:value="importCategory" placeholder="选择分类">
            <a-select-option value="Area">Area</a-select-option>
            <a-select-option value="Project">Project</a-select-option>
            <a-select-option value="Crucible/原矿">Crucible/原矿</a-select-option>
            <a-select-option value="Meditation">Meditation</a-select-option>
          </a-select>
        </a-form-item>
      </a-form>
    </a-modal>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, watch } from 'vue'
import { listPoolFiles, readPoolFile, savePoolFile, searchPool, importToKb } from '../api/pool'
import { message } from 'ant-design-vue'
import { SearchOutlined, FileOutlined } from '@ant-design/icons-vue'
import MarkdownIt from 'markdown-it'

const md = new MarkdownIt({ breaks: true, linkify: true })

const files = ref([])
const currentFile = ref(null)
const fileContent = ref(null)
const editContent = ref('')
const editing = ref(false)
const saving = ref(false)
const searchKeyword = ref('')
const showNewFile = ref(false)
const newFileName = ref('')
const showImportModal = ref(false)
const importTitle = ref('')
const importCategory = ref('Crucible/原矿')
const importing = ref(false)

const renderedContent = computed(() => {
  if (!fileContent.value) return ''
  return md.render(fileContent.value)
})

async function loadFiles() {
  try {
    const res = await listPoolFiles()
    files.value = res.data || []
  } catch { files.value = [] }
}

async function openFile(name) {
  currentFile.value = name
  editing.value = false
  try {
    const res = await readPoolFile(name)
    fileContent.value = res.data?.content || ''
    editContent.value = fileContent.value
  } catch {
    fileContent.value = ''
    message.error('读取文件失败')
  }
}

async function doSearch() {
  if (!searchKeyword.value.trim()) { loadFiles(); return }
  try {
    const res = await searchPool(searchKeyword.value)
    files.value = res.data || []
  } catch { files.value = [] }
}

let searchTimer = null
function onSearchChange() {
  clearTimeout(searchTimer)
  searchTimer = setTimeout(doSearch, 300)
}

async function createFile() {
  const name = (newFileName.value || '未命名') + '.md'
  try {
    await savePoolFile(name, '')
    message.success('创建成功')
    showNewFile.value = false
    newFileName.value = ''
    await loadFiles()
    openFile(name)
  } catch (e) {
    message.error('创建失败: ' + (e.response?.data?.message || e.message))
  }
}

async function saveFile() {
  saving.value = true
  try {
    await savePoolFile(currentFile.value, editContent.value)
    fileContent.value = editContent.value
    editing.value = false
    message.success('已保存')
  } catch (e) {
    message.error('保存失败: ' + (e.response?.data?.message || e.message))
  }
  saving.value = false
}

async function doImport() {
  importing.value = true
  try {
    const res = await importToKb(
      currentFile.value,
      importCategory.value,
      importTitle.value || currentFile.value?.replace('.md', '')
    )
    const doc = res.data
    message.success('已纳入成品库 (#' + doc?.id + ')')
    showImportModal.value = false
  } catch (e) {
    message.error('导入失败: ' + (e.response?.data?.message || e.message))
  }
  importing.value = false
}

onMounted(loadFiles)
</script>

<style scoped>
.pool-view {
  display: flex; height: 100%; background: var(--bg-body, #F5F0E8);
}
.pool-sidebar {
  width: 260px; border-right: 1px solid var(--border-muted, #e0dcd3);
  display: flex; flex-direction: column; background: var(--bg-card, #fff);
}
.pool-sidebar-header {
  display: flex; align-items: center; justify-content: space-between;
  padding: 12px 16px; border-bottom: 1px solid var(--border-muted, #e0dcd3);
}
.pool-title { font-size: 16px; font-weight: 700; }
.pool-search { padding: 8px 12px; }
.pool-file-list { flex: 1; overflow-y: auto; padding: 4px 0; }
.pool-file-item {
  padding: 6px 16px; cursor: pointer; display: flex; align-items: center; gap: 8px;
  font-size: 13px; color: var(--text-secondary, #555);
}
.pool-file-item:hover { background: var(--bg-hover, #f0ebe0); }
.pool-file-item.active { background: var(--bg-hover, #f0ebe0); font-weight: 600; color: var(--text-primary, #222); }
.pool-file-icon { font-size: 12px; opacity: 0.5; }
.pool-file-name { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.pool-empty { padding: 24px 16px; text-align: center; color: var(--text-muted, #999); font-size: 13px; }
.pool-stats { padding: 8px 12px; font-size: 11px; color: var(--text-muted, #999); border-top: 1px solid var(--border-muted, #e0dcd3); }
.pool-main { flex: 1; display: flex; flex-direction: column; overflow: hidden; }
.pool-toolbar {
  padding: 10px 16px; display: flex; align-items: center; justify-content: space-between;
  border-bottom: 1px solid var(--border-muted, #e0dcd3); background: var(--bg-card, #fff);
}
.pool-toolbar-actions { display: flex; gap: 8px; }
.pool-current-file { font-size: 14px; font-weight: 600; }
.pool-content {
  flex: 1; overflow-y: auto; padding: 24px 32px; max-width: 800px;
  line-height: 1.8; font-size: 14px;
}
.pool-editor {
  flex: 1; border: none; outline: none; resize: none; padding: 24px 32px;
  font-family: 'JetBrains Mono', 'Consolas', monospace; font-size: 14px; line-height: 1.7;
  background: var(--bg-body, #F5F0E8); color: var(--text-primary, #222);
}
.pool-placeholder {
  flex: 1; display: flex; align-items: center; justify-content: center;
  color: var(--text-muted, #999); font-size: 14px;
}
</style>
