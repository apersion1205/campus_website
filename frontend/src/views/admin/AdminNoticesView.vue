<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'

import * as extrasApi from '@/api/adminExtras'
import * as extras from '@/api/extras'
import type { NoticeItem, NoticeSource, Platform } from '@/api/extras'

const tab = ref('notices')
const CAT = extras.NOTICE_CATEGORY_LABEL
const STATUS_LABEL: Record<string, string> = { PENDING: '待审核', PUBLISHED: '已发布', HIDDEN: '已隐藏', IGNORED: '已忽略' }

// ---------- 通知审核 ----------
const noticeStatus = ref('PENDING')
const notices = ref<NoticeItem[]>([])
const noticeTotal = ref(0)
const noticePage = ref(1)
const crawling = ref(false)

async function loadNotices() {
  try {
    const page = await extrasApi.fetchAdminNotices({ status: noticeStatus.value || undefined, page: noticePage.value, size: 10 })
    notices.value = page.records
    noticeTotal.value = page.total
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载失败')
  }
}

async function noticeAction(row: NoticeItem, action: 'approve' | 'ignore' | 'hide' | 'delete') {
  try {
    if (action === 'approve') await extrasApi.approveNotice(row.id)
    else if (action === 'ignore') await extrasApi.ignoreNotice(row.id)
    else if (action === 'hide') await extrasApi.hideNotice(row.id)
    else await extrasApi.deleteNotice(row.id)
    ElMessage.success('操作成功')
    await loadNotices()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '操作失败')
  }
}

async function crawlNow() {
  crawling.value = true
  try {
    const res = await extrasApi.crawlNotices()
    ElMessage.success(`爬取完成，新增待审核通知 ${res.added} 条`)
    noticeStatus.value = 'PENDING'
    await loadNotices()
    await loadSources()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '爬取失败')
  } finally {
    crawling.value = false
  }
}

// ---------- 手动发布 ----------
const noticeDialog = reactive({
  visible: false,
  saving: false,
  editingId: null as number | null,
  form: { title: '', category: 'SCHOOL', publishTime: '', contentHtml: '', attachments: '' },
})

function openNotice(row?: NoticeItem) {
  noticeDialog.editingId = row?.id ?? null
  Object.assign(noticeDialog.form, {
    title: row?.title ?? '',
    category: row?.category ?? 'SCHOOL',
    publishTime: row?.publishTime ?? '',
    contentHtml: row?.contentHtml ?? '',
    attachments: row?.attachments ?? '',
  })
  noticeDialog.visible = true
}

async function submitNotice() {
  if (!noticeDialog.form.title.trim()) {
    ElMessage.warning('请填写标题')
    return
  }
  noticeDialog.saving = true
  try {
    const payload = {
      title: noticeDialog.form.title.trim(),
      category: noticeDialog.form.category,
      publishTime: noticeDialog.form.publishTime || undefined,
      contentHtml: noticeDialog.form.contentHtml || undefined,
      attachments: noticeDialog.form.attachments || undefined,
    }
    if (noticeDialog.editingId) await extrasApi.updateNotice(noticeDialog.editingId, payload)
    else await extrasApi.createNotice(payload)
    ElMessage.success('已保存')
    noticeDialog.visible = false
    await loadNotices()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '保存失败')
  } finally {
    noticeDialog.saving = false
  }
}

// ---------- 来源管理 ----------
const sources = ref<NoticeSource[]>([])
const sourceDialog = reactive({
  visible: false,
  saving: false,
  editingId: null as number | null,
  form: { name: '', category: 'JWC', listUrl: '', enabled: true },
})

async function loadSources() {
  try {
    sources.value = await extrasApi.fetchNoticeSources()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载失败')
  }
}

function openSource(row?: NoticeSource) {
  sourceDialog.editingId = row?.id ?? null
  Object.assign(sourceDialog.form, {
    name: row?.name ?? '',
    category: row?.category ?? 'JWC',
    listUrl: row?.listUrl ?? '',
    enabled: row ? row.enabled === 1 : true,
  })
  sourceDialog.visible = true
}

async function submitSource() {
  if (!sourceDialog.form.name.trim() || !/^https?:\/\/.+/.test(sourceDialog.form.listUrl.trim())) {
    ElMessage.warning('请填写名称和合法的列表页地址')
    return
  }
  sourceDialog.saving = true
  try {
    const payload = {
      name: sourceDialog.form.name.trim(),
      category: sourceDialog.form.category,
      listUrl: sourceDialog.form.listUrl.trim(),
      enabled: sourceDialog.form.enabled,
    }
    if (sourceDialog.editingId) await extrasApi.updateNoticeSource(sourceDialog.editingId, payload)
    else await extrasApi.createNoticeSource(payload)
    ElMessage.success('已保存')
    sourceDialog.visible = false
    await loadSources()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '保存失败')
  } finally {
    sourceDialog.saving = false
  }
}

async function removeSource(row: NoticeSource) {
  try {
    await extrasApi.deleteNoticeSource(row.id)
    ElMessage.success('已删除')
    await loadSources()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '删除失败')
  }
}

// ---------- 学习平台审核 ----------
const platformStatus = ref('PENDING')
const platforms = ref<Platform[]>([])

async function loadPlatforms() {
  try {
    platforms.value = await extrasApi.fetchAdminPlatforms(platformStatus.value || undefined)
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载失败')
  }
}

async function platformAction(row: Platform, action: 'approve' | 'reject' | 'hide') {
  try {
    if (action === 'approve') await extrasApi.approvePlatform(row.id)
    else if (action === 'reject') await extrasApi.rejectPlatform(row.id)
    else await extrasApi.hidePlatform(row.id)
    ElMessage.success('操作成功')
    await loadPlatforms()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '操作失败')
  }
}

onMounted(() => {
  void loadNotices()
  void loadSources()
  void loadPlatforms()
})
</script>

<template>
  <div>
    <header class="page-head">
      <h1>通知与平台管理</h1>
      <p>通知公告审核、手动发布、爬取来源管理与学习平台审核。</p>
    </header>

    <el-tabs v-model="tab">
      <el-tab-pane label="通知审核" name="notices">
        <div class="bar">
          <el-select v-model="noticeStatus" style="width: 130px" @change="noticePage = 1; loadNotices()">
            <el-option label="待审核" value="PENDING" />
            <el-option label="已发布" value="PUBLISHED" />
            <el-option label="已隐藏" value="HIDDEN" />
            <el-option label="已忽略" value="IGNORED" />
            <el-option label="全部" value="" />
          </el-select>
          <el-button @click="loadNotices">刷新</el-button>
          <el-button type="primary" :loading="crawling" @click="crawlNow">立即爬取</el-button>
        </div>
        <el-table :data="notices" empty-text="暂无通知">
          <el-table-column prop="title" label="标题" min-width="220" show-overflow-tooltip />
          <el-table-column label="来源" width="90"><template #default="{ row }">{{ CAT[row.category] ?? row.category }}</template></el-table-column>
          <el-table-column prop="publishTime" label="发布日期" width="110" />
          <el-table-column label="方式" width="80"><template #default="{ row }">{{ row.origin === 'MANUAL' ? '手动' : '爬取' }}</template></el-table-column>
          <el-table-column label="状态" width="90">
            <template #default="{ row }">
              <el-tag effect="plain" :type="row.status === 'PUBLISHED' ? 'success' : row.status === 'PENDING' ? 'warning' : 'info'">{{ STATUS_LABEL[row.status] ?? row.status }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="190" fixed="right">
            <template #default="{ row }">
              <template v-if="row.status === 'PENDING'">
                <el-button link type="success" @click="noticeAction(row, 'approve')">发布</el-button>
                <el-button link type="info" @click="noticeAction(row, 'ignore')">忽略</el-button>
              </template>
              <el-button v-if="row.status === 'PUBLISHED'" link type="warning" @click="noticeAction(row, 'hide')">下架</el-button>
              <el-button link type="primary" @click="openNotice(row)">编辑</el-button>
              <el-button link type="danger" @click="noticeAction(row, 'delete')">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
        <el-pagination v-if="noticeTotal > 10" v-model:current-page="noticePage" :page-size="10" :total="noticeTotal" layout="prev, pager, next" class="pager" @current-change="loadNotices" />
      </el-tab-pane>

      <el-tab-pane label="手动发布" name="publish">
        <el-button type="primary" @click="openNotice()">新建通知</el-button>
        <p class="hint">手动发布的通知直接生效并展示在"通知公告"中。</p>
      </el-tab-pane>

      <el-tab-pane label="来源管理" name="sources">
        <div class="bar">
          <el-button type="primary" @click="openSource()">新增来源</el-button>
          <el-button :loading="crawling" @click="crawlNow">立即爬取</el-button>
        </div>
        <el-table :data="sources" empty-text="暂无来源">
          <el-table-column prop="name" label="来源名称" width="150" />
          <el-table-column label="分类" width="90"><template #default="{ row }">{{ CAT[row.category] ?? row.category }}</template></el-table-column>
          <el-table-column prop="listUrl" label="列表页地址" min-width="220" show-overflow-tooltip />
          <el-table-column label="启用" width="70"><template #default="{ row }">{{ row.enabled === 1 ? '是' : '否' }}</template></el-table-column>
          <el-table-column prop="lastCrawlAt" label="最近爬取" width="160" />
          <el-table-column label="操作" width="120" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" @click="openSource(row)">编辑</el-button>
              <el-button link type="danger" @click="removeSource(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <el-tab-pane label="学习平台审核" name="platforms">
        <div class="bar">
          <el-select v-model="platformStatus" style="width: 130px" @change="loadPlatforms">
            <el-option label="待审核" value="PENDING" />
            <el-option label="已通过" value="APPROVED" />
            <el-option label="已驳回" value="REJECTED" />
            <el-option label="已隐藏" value="HIDDEN" />
            <el-option label="全部" value="" />
          </el-select>
          <el-button @click="loadPlatforms">刷新</el-button>
        </div>
        <el-table :data="platforms" empty-text="暂无学习平台">
          <el-table-column prop="name" label="名称" width="140" />
          <el-table-column prop="description" label="简介" min-width="200" show-overflow-tooltip />
          <el-table-column prop="url" label="链接" min-width="180" show-overflow-tooltip />
          <el-table-column label="状态" width="90"><template #default="{ row }">{{ row.status }}</template></el-table-column>
          <el-table-column label="操作" width="150" fixed="right">
            <template #default="{ row }">
              <template v-if="row.status === 'PENDING' || row.status === 'REJECTED'">
                <el-button link type="success" @click="platformAction(row, 'approve')">通过</el-button>
              </template>
              <el-button v-if="row.status === 'PENDING'" link type="danger" @click="platformAction(row, 'reject')">驳回</el-button>
              <el-button v-if="row.status === 'APPROVED'" link type="warning" @click="platformAction(row, 'hide')">下架</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>
    </el-tabs>

    <el-dialog v-model="noticeDialog.visible" :title="noticeDialog.editingId ? '编辑通知' : '发布通知'" width="min(620px, 94vw)">
      <el-form label-position="top">
        <el-form-item label="标题" required><el-input v-model="noticeDialog.form.title" maxlength="255" /></el-form-item>
        <div class="form-row">
          <el-form-item label="来源分类">
            <el-select v-model="noticeDialog.form.category" style="width: 100%">
              <el-option v-for="(label, key) in CAT" :key="key" :label="label" :value="key" />
            </el-select>
          </el-form-item>
          <el-form-item label="发布日期"><el-date-picker v-model="noticeDialog.form.publishTime" type="date" value-format="YYYY-MM-DD" style="width: 100%" /></el-form-item>
        </div>
        <el-form-item label="正文（支持 HTML，保存时自动净化）">
          <el-input v-model="noticeDialog.form.contentHtml" type="textarea" :rows="6" maxlength="200000" />
        </el-form-item>
        <el-form-item label="附件（可选，JSON 数组：[{name,url}]）">
          <el-input v-model="noticeDialog.form.attachments" type="textarea" :rows="2" maxlength="5000" placeholder='[{"name":"附件.pdf","url":"https://..."}]' />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="noticeDialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="noticeDialog.saving" @click="submitNotice">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="sourceDialog.visible" :title="sourceDialog.editingId ? '编辑来源' : '新增来源'" width="min(520px, 92vw)">
      <el-form label-position="top">
        <el-form-item label="来源名称" required><el-input v-model="sourceDialog.form.name" maxlength="64" /></el-form-item>
        <el-form-item label="分类">
          <el-select v-model="sourceDialog.form.category" style="width: 100%">
            <el-option v-for="(label, key) in CAT" :key="key" :label="label" :value="key" />
          </el-select>
        </el-form-item>
        <el-form-item label="列表页地址" required><el-input v-model="sourceDialog.form.listUrl" maxlength="512" placeholder="https://..." /></el-form-item>
        <el-form-item label="启用"><el-switch v-model="sourceDialog.form.enabled" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="sourceDialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="sourceDialog.saving" @click="submitSource">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.page-head h1 {
  margin: 0 0 4px;
  font-size: 24px;
}

.page-head p {
  margin: 0 0 12px;
  color: var(--campus-text-secondary);
  font-size: 15.6px;
}

.bar {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 12px;
}

.hint {
  color: var(--campus-text-secondary);
  font-size: 14.4px;
}

.pager {
  margin-top: 12px;
  justify-content: center;
}

.form-row {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}
</style>
