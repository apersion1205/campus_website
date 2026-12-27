<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'

import * as extras from '@/api/extras'
import { goBack } from '@/utils/navigation'

const route = useRoute()
const router = useRouter()
const query = reactive({
  category: typeof route.query.category === 'string' ? route.query.category : '',
  page: 1,
  size: 10,
})
const items = ref<extras.NoticeItem[]>([])
const total = ref(0)
const loading = ref(false)
const detail = reactive({ visible: false, loading: false, item: null as extras.NoticeItem | null })

async function load() {
  loading.value = true
  try {
    const page = await extras.fetchNotices({ category: query.category || undefined, page: query.page, size: query.size })
    items.value = page.records
    total.value = page.total
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载失败')
  } finally {
    loading.value = false
  }
}

function backToPrevious() {
  goBack(router, { name: 'library' })
}

function search() {
  query.page = 1
  void load()
}

async function open(id: number) {
  detail.visible = true
  detail.loading = true
  detail.item = null
  try {
    detail.item = await extras.fetchNoticeDetail(id)
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载失败')
    detail.visible = false
  } finally {
    detail.loading = false
  }
}

onMounted(load)
</script>

<template>
  <div class="page">
    <div class="container">
      <el-button link type="primary" @click="backToPrevious">‹ 返回上一级</el-button>
      <header class="head">
        <div>
          <h1>通知公告</h1>
          <p>自动汇总学校官网与教务处的最新通知，按发布日期倒序排列。</p>
        </div>
      </header>

      <div class="filter-row">
        <el-select v-model="query.category" style="width: 140px" @change="search">
          <el-option label="全部来源" value="" />
          <el-option v-for="(label, key) in extras.NOTICE_CATEGORY_LABEL" :key="key" :label="label" :value="key" />
        </el-select>
        <el-button @click="load">刷新</el-button>
      </div>

      <div v-loading="loading" class="list">
        <article v-for="item in items" :key="item.id" class="item" @click="open(item.id)">
          <div>
            <h3>{{ item.title }}</h3>
            <p class="meta">
              <el-tag size="small" effect="plain">{{ extras.NOTICE_CATEGORY_LABEL[item.category] ?? item.category }}</el-tag>
              <span>{{ item.publishTime || item.createdAt?.slice(0, 10) }}</span>
            </p>
          </div>
          <span class="arrow">›</span>
        </article>
        <p v-if="!loading && items.length === 0" class="empty">暂无通知公告</p>
      </div>
      <el-pagination v-if="total > query.size" v-model:current-page="query.page" :page-size="query.size" :total="total" layout="prev, pager, next" class="pager" @current-change="load" />
    </div>

    <el-dialog v-model="detail.visible" :title="detail.item?.title || '通知详情'" width="min(720px, 94vw)">
      <div v-loading="detail.loading" class="detail">
        <template v-if="detail.item">
          <p class="detail__meta">
            {{ extras.NOTICE_CATEGORY_LABEL[detail.item.category] ?? detail.item.category }}
            · {{ detail.item.publishTime || detail.item.createdAt?.slice(0, 10) }}
            <a v-if="detail.item.originalUrl" :href="detail.item.originalUrl" target="_blank" rel="noopener noreferrer">查看原文</a>
          </p>
          <div class="detail__body" v-html="detail.item.contentHtml || '<p>暂无正文</p>'" />
          <div v-if="extras.parseAttachments(detail.item).length > 0" class="attachments">
            <strong>附件</strong>
            <ul>
              <li v-for="(att, idx) in extras.parseAttachments(detail.item)" :key="idx">
                <a :href="att.url" target="_blank" rel="noopener noreferrer">{{ att.name }}</a>
              </li>
            </ul>
          </div>
        </template>
      </div>
    </el-dialog>
  </div>
</template>

<style scoped>
.page {
  padding: 24px 0 56px;
}

.head {
  margin: 10px 0 14px;
}

.head h1 {
  margin: 0 0 4px;
  font-size: 26.4px;
}

.head p {
  margin: 0;
  color: var(--campus-text-secondary);
  font-size: 15.6px;
}

.filter-row {
  display: flex;
  gap: 8px;
  margin-bottom: 12px;
}

.list {
  display: flex;
  flex-direction: column;
  gap: 8px;
  min-height: 60px;
}

.item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 12px 14px;
  border: 1px solid var(--campus-border);
  border-radius: 10px;
  background: var(--campus-surface);
  cursor: pointer;
}

.item:hover {
  border-color: var(--campus-primary);
}

.item h3 {
  margin: 0 0 4px;
  font-size: 18px;
}

.meta {
  display: flex;
  align-items: center;
  gap: 8px;
  margin: 0;
  color: var(--campus-text-secondary);
  font-size: 14.4px;
}

.arrow {
  color: var(--campus-text-secondary);
  font-size: 21.6px;
}

.empty {
  color: var(--campus-text-secondary);
  font-size: 15.6px;
}

.pager {
  margin-top: 14px;
  justify-content: center;
}

.detail {
  min-height: 120px;
}

.detail__meta {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin: 0 0 12px;
  color: var(--campus-text-secondary);
  font-size: 15.6px;
}

.detail__meta a {
  color: var(--campus-primary);
}

.detail__body {
  line-height: 1.75;
  font-size: 16.8px;
  overflow-wrap: anywhere;
}

.detail__body :deep(img) {
  max-width: 100%;
  height: auto;
}

.detail__body :deep(table) {
  border-collapse: collapse;
  max-width: 100%;
}

.detail__body :deep(th),
.detail__body :deep(td) {
  border: 1px solid var(--campus-border);
  padding: 4px 8px;
}

.attachments {
  margin-top: 16px;
  padding-top: 12px;
  border-top: 1px solid var(--campus-border);
  font-size: 16.8px;
}

.attachments ul {
  margin: 8px 0 0;
  padding-left: 18px;
}

.attachments a {
  color: var(--campus-primary);
}
</style>
