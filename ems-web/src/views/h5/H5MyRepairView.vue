<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { cancelRepair, fetchMyRepairs } from '@/api/repair'
import type { RepairRow } from '@/types/repair'

const router = useRouter()
const loading = ref(false)
const rows = ref<RepairRow[]>([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = 10
const finished = ref(false)

function orderStatusTagType(status?: string | null): 'success' | 'warning' | 'info' | 'danger' | 'primary' {
  if (!status) return 'info'
  if (status === 'PENDING') return 'info'
  if (status === 'ASSIGNED') return 'primary'
  if (status === 'IN_PROGRESS') return 'warning'
  if (status === 'WAITING_CONFIRM') return 'danger'
  if (status === 'CLOSED') return 'success'
  return 'info'
}

async function load(reset = false) {
  if (reset) {
    pageNum.value = 1
    rows.value = []
    finished.value = false
  }
  loading.value = true
  try {
    const page = await fetchMyRepairs({ pageNum: pageNum.value, pageSize })
    rows.value = reset ? page.list : [...rows.value, ...page.list]
    total.value = page.total
    finished.value = rows.value.length >= page.total
  } finally {
    loading.value = false
  }
}

function loadMore() {
  if (finished.value || loading.value) return
  pageNum.value += 1
  void load()
}

async function cancel(row: RepairRow) {
  let reason = ''
  try {
    const result = await ElMessageBox.prompt(`撤销报修 ${row.requestNo}？`, '撤销报修', {
      confirmButtonText: '确认撤销',
      cancelButtonText: '返回',
      inputPlaceholder: '撤销原因（可留空）'
    })
    reason = result.value
  } catch {
    return
  }
  try {
    await cancelRepair(row.id, reason)
    ElMessage.success('已撤销')
    await load(true)
  } catch {
    /* 拦截器已提示 */
  }
}

onMounted(() => {
  void load(true)
})
</script>

<template>
  <div class="h5-page">
    <header class="h5-header">
      <span class="back" @click="router.push('/dashboard')">←</span>
      <span class="title">我的报修</span>
      <span class="scan" @click="router.push('/h5/repair')">扫码报修</span>
    </header>

    <main class="h5-body" v-loading="loading">
      <el-empty v-if="!rows.length && !loading" description="还没有报修记录">
        <el-button type="primary" @click="router.push('/h5/repair')">去扫码报修</el-button>
      </el-empty>

      <div v-for="row in rows" :key="row.id" class="card">
        <div class="card-head">
          <span class="no">{{ row.requestNo }}</span>
          <el-tag size="small" :type="orderStatusTagType(row.orderStatus)">
            {{ row.orderStatusLabel || row.statusLabel }}
          </el-tag>
        </div>
        <div class="equip">{{ row.equipmentName }} <span class="code">{{ row.equipmentCode }}</span></div>
        <div class="desc">{{ row.faultDesc }}</div>
        <div class="meta">
          <span>{{ row.createdAt }}</span>
          <span>{{ row.priorityLabel }}{{ row.isDowntime ? ' · 停机' : '' }}</span>
        </div>
        <div v-if="row.orderNo" class="order">工单 {{ row.orderNo }}</div>
        <div class="actions">
          <el-button
            v-if="row.workOrderId"
            link
            type="primary"
            @click="router.push(`/workorder/${row.workOrderId}`)"
          >
            查看工单
          </el-button>
          <el-button v-if="row.canCancel" link type="danger" @click="cancel(row)">撤销</el-button>
        </div>
      </div>

      <div v-if="rows.length && !finished" class="more">
        <el-button text :loading="loading" @click="loadMore">加载更多</el-button>
      </div>
      <div v-else-if="rows.length" class="more sub">没有更多了</div>
    </main>
  </div>
</template>

<style scoped>
.h5-page {
  min-height: 100vh;
  background: #f5f6f8;
  max-width: 640px;
  margin: 0 auto;
}
.h5-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  height: 48px;
  padding: 0 12px;
  background: #fff;
  border-bottom: 1px solid #ebeef5;
  position: sticky;
  top: 0;
  z-index: 10;
}
.title {
  font-size: 16px;
  font-weight: 600;
}
.back,
.scan {
  font-size: 14px;
  color: #409eff;
  cursor: pointer;
}
.h5-body {
  padding: 12px;
}
.card {
  background: #fff;
  border-radius: 8px;
  padding: 12px;
  margin-bottom: 10px;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.04);
}
.card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.no {
  font-size: 13px;
  color: #909399;
}
.equip {
  font-size: 15px;
  font-weight: 600;
  margin: 6px 0 2px;
}
.code {
  font-size: 12px;
  color: #909399;
  font-weight: 400;
}
.desc {
  font-size: 13px;
  color: #606266;
  overflow: hidden;
  text-overflow: ellipsis;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
}
.meta {
  display: flex;
  justify-content: space-between;
  font-size: 12px;
  color: #909399;
  margin-top: 6px;
}
.order {
  font-size: 12px;
  color: #409eff;
  margin-top: 4px;
}
.actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 4px;
}
.more {
  text-align: center;
  padding: 8px 0 16px;
}
.sub {
  color: #909399;
  font-size: 12px;
}
</style>
