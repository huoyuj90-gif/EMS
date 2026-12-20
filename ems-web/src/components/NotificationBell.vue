<script setup lang="ts">
import { onMounted, onUnmounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  fetchNotifications,
  fetchUnreadCount,
  markAllNotificationsRead,
  markNotificationRead
} from '@/api/repair'
import type { NotificationRow } from '@/types/repair'

const router = useRouter()
const unread = ref(0)
const drawerVisible = ref(false)
const loading = ref(false)
const unreadOnly = ref(false)
const rows = ref<NotificationRow[]>([])
const pageNum = ref(1)
const total = ref(0)
const pageSize = 20

let timer: number | undefined

async function refreshCount() {
  try {
    const result = await fetchUnreadCount()
    unread.value = result.count
  } catch {
    /* 未登录或网络异常时静默，避免打扰 */
  }
}

async function loadList(reset = false) {
  if (reset) pageNum.value = 1
  loading.value = true
  try {
    const page = await fetchNotifications(pageNum.value, pageSize, unreadOnly.value || undefined)
    rows.value = page.list
    total.value = page.total
  } finally {
    loading.value = false
  }
}

async function openDrawer() {
  drawerVisible.value = true
  await loadList(true)
}

async function markRead(row: NotificationRow) {
  if (!row.isRead) {
    try {
      await markNotificationRead(row.id)
      row.isRead = true
      await refreshCount()
    } catch {
      /* 拦截器已提示 */
    }
  }
  if (row.refType === 'WORK_ORDER' && row.refId) {
    drawerVisible.value = false
    void router.push(`/workorder/${row.refId}`)
  } else if (row.refType === 'SUPPLEMENT') {
    drawerVisible.value = false
    void router.push('/supplement/list')
  }
}

async function readAll() {
  try {
    await markAllNotificationsRead()
    ElMessage.success('已全部标记为已读')
    await Promise.all([refreshCount(), loadList()])
  } catch {
    /* 拦截器已提示 */
  }
}

async function switchUnreadOnly(value: boolean) {
  unreadOnly.value = value
  await loadList(true)
}

onMounted(() => {
  void refreshCount()
  timer = window.setInterval(refreshCount, 60_000)
})

onUnmounted(() => {
  if (timer) window.clearInterval(timer)
})
</script>

<template>
  <div class="bell-wrap">
    <el-tooltip content="站内通知（每 60 秒自动刷新）" placement="bottom">
      <el-badge :value="unread" :show-zero="false" :max="99" class="bell">
        <el-icon size="18" @click="openDrawer"><Bell /></el-icon>
      </el-badge>
    </el-tooltip>

    <el-drawer v-model="drawerVisible" title="站内通知" size="420px">
      <div class="drawer-toolbar">
        <el-switch
          v-model="unreadOnly"
          active-text="仅看未读"
          @change="switchUnreadOnly(Boolean($event))"
        />
        <el-button link type="primary" :disabled="unread === 0" @click="readAll">全部已读</el-button>
      </div>

      <div v-loading="loading" class="list">
        <el-empty v-if="!rows.length" description="暂无通知" :image-size="70" />
        <div
          v-for="row in rows"
          :key="row.id"
          class="item"
          :class="{ unread: !row.isRead }"
          @click="markRead(row)"
        >
          <div class="item-head">
            <span class="title">{{ row.title }}</span>
            <span class="time">{{ row.createdAt }}</span>
          </div>
          <div class="content">{{ row.content }}</div>
          <el-tag v-if="!row.isRead" size="small" type="danger" effect="plain" class="dot">未读</el-tag>
        </div>
      </div>

      <div class="pager">
        <el-pagination
          v-model:current-page="pageNum"
          :page-size="pageSize"
          :total="total"
          layout="prev, pager, next"
          small
          @current-change="loadList()"
        />
      </div>
    </el-drawer>
  </div>
</template>

<style scoped>
.bell-wrap {
  display: flex;
  align-items: center;
}
.bell {
  cursor: pointer;
  color: #4b5563;
}
.drawer-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}
.list {
  display: flex;
  flex-direction: column;
  gap: 10px;
  min-height: 200px;
}
.item {
  position: relative;
  border: 1px solid #e8ebf0;
  border-radius: 6px;
  padding: 8px 10px;
  cursor: pointer;
  transition: background 0.15s ease;
}
.item:hover {
  background: #f5f7fa;
}
.item.unread {
  border-left: 3px solid #409eff;
  background: #f3f8ff;
}
.item-head {
  display: flex;
  justify-content: space-between;
  gap: 8px;
}
.title {
  font-weight: 600;
  font-size: 13px;
}
.time {
  color: #909399;
  font-size: 12px;
  white-space: nowrap;
}
.content {
  color: #606266;
  font-size: 13px;
  margin-top: 4px;
  line-height: 1.4;
}
.dot {
  margin-top: 6px;
}
.pager {
  display: flex;
  justify-content: center;
  margin-top: 12px;
}
</style>
