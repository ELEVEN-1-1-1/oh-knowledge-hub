# 阅读模式 Wiki 术语查询-设计文档

> 目标：在阅读模式右侧提供 Wiki 搜索框，选中正文术语可直接查询 Wikidata 并在右侧弹出解释。
> 版本 v1：手动查询（不做自动术语抽取），代理走系统默认。

## 背景与问题

现有 Wikidata 增强（`enhanceDoc(title)`）是**文档标题级**的：拿整篇文档标题去 Wikidata 搜实体。问题：

1. 教程文档标题多为普通短语（如"灾难性回溯"），不是专有名词，Wikidata 搜不到对应实体
2. 真正值得查的是正文里的**术语**（V8、ECMAScript、SpiderMonkey 等），现有实现够不到
3. 代理硬编码 `127.0.0.1:7890`，与用户实际网络环境（系统默认代理）不一致

## 方案概述

阅读模式右栏（TOC 下方）新增"Wiki 查询"区块：

- **搜索框**：输入关键词或选中正文自动填充 → 搜索 Wikidata → 候选列表 → 选中实体 → 右侧弹出解释卡片
- **选中即填**：正文里选中文字，自动填充到搜索框（不自动搜，避免误触）
- **代理**：后端 Wikidata 请求改走 JVM 系统默认代理（`ProxySelector.getDefault()`），不再硬编码

## 交互流程

```
阅读正文 → 选中"V8" → 搜索框自动填入"V8"
  → 点击搜索（或回车）
  → 右栏显示候选列表：[V8 (JS引擎) / V8 (其他含义) ...]
  → 点击候选 → 拉取实体详情
  → 显示解释卡片：标签 / 描述 / 关联关系（实例类型、属于、子类...）/ Wikidata 链接
```

## 技术方案

### 1. 后端：代理改走系统默认

**现状**（`WikidataService.init()`）：

```java
var wd = kbProperties.getWikidata();
factory.setProxy(new Proxy(Proxy.Type.HTTP, new InetSocketAddress(wd.getProxyHost(), wd.getProxyPort())));
```

**改为**：

```java
// 不显式设置 Proxy，RestTemplate 默认使用 JVM ProxySelector（= Windows 系统代理）
factory.setProxy(java.net.Proxy.NO_PROXY); // 仅当要禁用代理时
```

关键点：`SimpleClientHttpRequestFactory` 不设置 proxy 时，默认走 `ProxySelector.getDefault()`，即 JVM 启动时读取的系统代理（Windows 的 Internet 选项设置）。**无需任何代码配置**，与系统网络环境自动对齐。

清理：`KbProperties.Wikidata`（proxyHost/proxyPort）字段可移除或保留为禁用开关。

### 2. 后端：现有接口已够用

`WikidataController` 已有三个接口，前端全部复用：

| 接口 | 用途 |
|---|---|
| `GET /wikidata/search?q=关键词` | 搜索实体候选列表 |
| `GET /wikidata/entity/{qid}` | 拉取实体详情 + 关联关系 |

**无需新增后端接口**。

### 3. 前端：右栏 Wiki 查询区块

**位置**：`DocDetailView.vue` 右栏 `.toc-sidebar` 下方新增 `.wiki-query` 区块。

**结构**：

```html
<div class="wiki-query">
  <div class="wiki-query-title">🔍 Wiki 查询</div>
  <div class="wiki-query-input">
    <input v-model="wikiQuery" placeholder="搜索专有名词..." @keyup.enter="searchWiki" />
    <button @click="searchWiki">搜索</button>
  </div>

  <!-- 候选列表 -->
  <div v-if="wikiCandidates.length" class="wiki-candidates">
    <div v-for="c in wikiCandidates" :key="c.qid" class="wiki-candidate"
         @click="selectWikiEntity(c.qid)">
      {{ c.label }} <span class="wiki-qid">{{ c.qid }}</span>
      <div class="wiki-candidate-desc">{{ c.description }}</div>
    </div>
  </div>

  <!-- 实体解释卡片 -->
  <div v-if="wikiEntity" class="wiki-entity-card">
    <div class="wiki-entity-label">{{ wikiEntity.label }}</div>
    <div class="wiki-entity-desc">{{ wikiEntity.description }}</div>
    <div v-for="(items, relation) in wikiEntity.relations" :key="relation" class="wiki-rel-group">
      <div class="wiki-rel-label">{{ relation }}</div>
      <a v-for="item in items" :key="item.qid" class="wiki-rel-item"
         :href="'https://www.wikidata.org/wiki/' + item.qid" target="_blank">
        {{ item.label }} <span class="wiki-qid">{{ item.qid }}</span>
      </a>
    </div>
  </div>
</div>
```

**选中即填**：

```js
// 监听正文选中
function onSelection() {
  const sel = window.getSelection().toString().trim()
  if (sel && sel.length <= 30) {   // 限制长度，避免整段误填
    wikiQuery.value = sel
  }
}
// 正文容器监听 mouseup / selectionchange
```

**搜索**：

```js
async function searchWiki() {
  wikiCandidates.value = []
  wikiEntity.value = null
  const r = await searchWikidata(wikiQuery.value.trim())
  wikiCandidates.value = r.data || []
}

async function selectWikiEntity(qid) {
  const r = await getWikidataEntity(qid)
  wikiEntity.value = r.data
  wikiCandidates.value = []
}
```

**状态**：`wikiQuery` / `wikiCandidates` / `wikiEntity` / `loadingWiki`。

### 4. 现有 enhanceDoc 的去留

`enhanceDoc(title)`（标题级自动增强）保留但**不再自动触发**——阅读模式右下角不再主动加载。原因是标题级增强价值低（如上分析），且与手动查询冲突（两套展示）。改为：仅在用户手动搜索后展示，或直接移除入口。

> 决策点：保留 enhanceDoc 逻辑但去掉自动调用 vs 彻底移除。建议保留代码（`enhanceDoc` 接口仍存在），前端不再调用。

## 交互细节

| 场景 | 行为 |
|---|---|
| 选中文字 | 自动填充搜索框（≤30 字符，超出忽略） |
| 点搜索 / 回车 | 请求候选列表 |
| 点候选 | 拉详情，显示解释卡片 |
| 无结果 | 显示"未找到相关实体" |
| 代理不可用 | 显示错误提示（"Wiki 连接失败，请检查网络代理"） |
| 清空 | 搜索框清空时清除候选与卡片 |

## 实施步骤

| 阶段 | 内容 | 工作量 |
|---|---|---|
| 1 | 后端代理改系统默认（WikidataService.init 去显式 Proxy） | ~0.5h |
| 2 | 前端右栏 Wiki 查询区块（搜索框 + 候选列表 + 解释卡片） | ~2h |
| 3 | 选中即填（selection 监听）+ 状态管理 + 错误提示 | ~1h |
| 4 | DocDetailView 移除 enhanceDoc 自动调用，清理旧 Wikidata 区块 | ~0.5h |

## 风险与取舍

- **系统代理依赖**：改走系统默认后，代理不可用时 Wikidata 全部失败。需明确错误提示；如需回退，保留 KbProperties 代理配置作为 override 开关
- **选中监听误触**：`mouseup` 选中普通文字也会填充搜索框——限制长度 + 仅"有选中"时填充，不自动搜索，误触成本低
- **搜索语言**：`wbsearchentities&language=zh` 中文优先，英文术语（V8）也能命中（标签含英文）；候选列表给用户选择权，缓解消歧
- **右栏空间**：TOC + Wiki 查询同栏，长文档 TOC 长时 Wiki 区块被挤到下面——Wiki 区块 sticky 或可折叠，优先保证可见
