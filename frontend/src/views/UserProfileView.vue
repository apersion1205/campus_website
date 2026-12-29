<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'

import * as usersApi from '@/api/users'
import type { PublicProfileView } from '@/api/users'
import { useUserStore } from '@/stores/user'
import { formatDateTime } from '@/utils/format'
import { goBack } from '@/utils/navigation'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const profile = ref<PublicProfileView | null>(null)
const loading = ref(false)
const isSelf = computed(() => Boolean(userStore.user && profile.value && userStore.user.id === profile.value.id))

async function load() {
  const id = Number(route.params.id)
  if (!Number.isFinite(id) || id <= 0) {
    ElMessage.error('用户不存在')
    profile.value = null
    return
  }
  loading.value = true
  try {
    profile.value = await usersApi.fetchPublicProfile(id)
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载用户主页失败')
    profile.value = null
  } finally {
    loading.value = false
  }
}

function backToPrevious() {
  goBack(router, { name: 'home' })
}

function startChat() {
  if (!profile.value) return
  router.push({ name: 'messages', query: { peerId: profile.value.id, peerNickname: profile.value.nickname } })
}

function goMaterial(id: number) {
  router.push({ name: 'material-detail', params: { id } })
}

onMounted(load)
watch(() => route.params.id, load)
</script>

<template>
  <div class="profile-page">
    <div class="container">
      <el-button link type="primary" class="back" @click="backToPrevious">‹ 返回上一级</el-button>

      <template v-if="profile">
        <section class="card head-card">
          <el-avatar :size="88" :src="profile.avatarUrl || undefined" class="head-card__avatar">
            {{ (profile.nickname || '同').slice(0, 1) }}
          </el-avatar>
          <div class="head-card__main">
            <div class="head-card__title">
              <h1>{{ profile.nickname || '同学' }}</h1>
              <el-button v-if="!isSelf" type="primary" size="small" @click="startChat">发私信</el-button>
              <el-tag v-else size="small" effect="plain">我的主页</el-tag>
            </div>
            <p class="head-card__sign">{{ profile.signature || '这位同学很低调，还没有填写个性签名。' }}</p>
            <p class="head-card__meta">
              <span v-if="profile.college">学院：{{ profile.college }}</span>
              <span v-if="profile.major">专业：{{ profile.major }}</span>
              <span v-if="profile.createdAt">加入于 {{ formatDateTime(profile.createdAt).slice(0, 10) }}</span>
            </p>
          </div>
        </section>

        <section class="stats">
          <div class="stat"><strong>{{ profile.materialCount }}</strong><span>已发布资料</span></div>
          <div class="stat"><strong>{{ profile.commentCount }}</strong><span>已发布评论</span></div>
          <div class="stat"><strong>{{ profile.receivedLikes }}</strong><span>获赞总数</span></div>
        </section>

        <section class="card">
          <h2>TA 的资料</h2>
          <p v-if="profile.materials.length === 0" class="empty">暂无已发布的资料</p>
          <ul v-else class="entry-list">
            <li v-for="m in profile.materials" :key="m.id" class="entry" @click="goMaterial(m.id)">
              <div class="entry__main">
                <strong>{{ m.title }}</strong>
                <span class="entry__meta">
                  {{ m.category === 'COURSE' ? '课程资料' : '资源分享' }}
                  <template v-if="m.courseName"> · {{ m.courseName }}</template>
                  <template v-if="m.updatedAt"> · {{ m.updatedAt.slice(0, 10) }}</template>
                </span>
              </div>
              <span class="entry__stats">评分 {{ Number(m.ratingAvg).toFixed(1) }} · 点赞 {{ m.likeCount }} · 评论 {{ m.commentCount }}</span>
            </li>
          </ul>
        </section>

        <section class="card">
          <h2>TA 的评论</h2>
          <p v-if="profile.comments.length === 0" class="empty">暂无已发布的评论</p>
          <ul v-else class="entry-list">
            <li v-for="c in profile.comments" :key="c.commentId" class="entry" @click="goMaterial(c.materialId)">
              <div class="entry__main">
                <strong class="entry__comment">“{{ c.content }}”</strong>
                <span class="entry__meta">评论于《{{ c.materialTitle }}》 · {{ formatDateTime(c.createdAt).slice(0, 16) }}</span>
              </div>
            </li>
          </ul>
        </section>
      </template>
      <el-skeleton v-else :rows="6" animated />
    </div>
  </div>
</template>

<style scoped>
.profile-page {
  padding: 24px 0 56px;
}

.back {
  margin-bottom: 10px;
}

.card {
  background: var(--campus-surface);
  border: 1px solid var(--campus-border);
  border-radius: var(--campus-radius);
  padding: 20px;
  margin-bottom: 16px;
}

.head-card {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 20px;
}

.head-card__avatar {
  flex-shrink: 0;
  background: var(--campus-primary);
  color: #ffffff;
  font-size: 36px;
}

.head-card__main {
  flex: 1;
  min-width: 220px;
}

.head-card__title {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
}

.head-card__title h1 {
  margin: 0;
  font-size: 28.8px;
}

.head-card__sign {
  margin: 8px 0 6px;
  color: var(--campus-text);
  font-size: 16.8px;
  white-space: pre-wrap;
}

.head-card__meta {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 16px;
  margin: 0;
  color: var(--campus-text-secondary);
  font-size: 14.4px;
}

.stats {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
  margin-bottom: 16px;
}

.stat {
  display: flex;
  flex-direction: column;
  align-items: center;
  padding: 14px;
  border: 1px solid var(--campus-border);
  border-radius: var(--campus-radius);
  background: var(--campus-surface);
}

.stat strong {
  font-size: 30px;
  color: var(--campus-primary);
}

.stat span {
  color: var(--campus-text-secondary);
  font-size: 14.4px;
}

.card h2 {
  margin: 0 0 12px;
  font-size: 21.6px;
}

.entry-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.entry {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 12px 14px;
  border: 1px solid var(--campus-border);
  border-radius: 10px;
  cursor: pointer;
}

.entry:hover {
  border-color: var(--campus-primary);
}

.entry__main {
  display: flex;
  flex-direction: column;
  gap: 4px;
  min-width: 0;
  flex: 1;
}

.entry__main strong {
  font-size: 16.8px;
}

.entry__comment {
  font-weight: 500;
}

.entry__meta,
.entry__stats {
  color: var(--campus-text-secondary);
  font-size: 14.4px;
}

.empty {
  margin: 0;
  color: var(--campus-text-secondary);
  font-size: 15.6px;
}
</style>
