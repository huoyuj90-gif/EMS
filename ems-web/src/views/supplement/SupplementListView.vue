<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  approveSupplement,
  fetchPendingSupplements,
  fetchSupplements,
  rejectSupplement,
  withdrawSupplement
} from '@/api/spare'
import type { SupplementRow } from '@/types/spare'

const activeTab = ref<'pending' | 'all'>('pending')
const loading = ref(false)
const rows = ref<SupplementRow[]>([])
const pendingRows = ref<SupplementRow[]>([])
const total = ref(0)

const query = reactive({
  status: '',
  keyword: '',
  pageNum: 1,
  pageSize: 10
})

const statusOptions = [
  { value: 'PENDING_APPROVAL', label: '待审批' },
  { value: 'MERGED', label: '已并入' },
  { value: 'REJECTED', label: '已拒绝' },
  { value: 'WITHDRAWN', label: '已撤回' },
  { value: 'INVALID', label: '已失效' }
]

function statusTag(status: string): 'success' | 'warning' | 'info' | 'danger' {
  if (status === 'MERGED') return 'success'
  if (status === 'PENDING_APPROVAL') return 'warning'
  if (status === 'REJECTED') return 'danger'
  return 'info'
}

async function loadAll() {
  loading.value = true
  try {
    const page = await fetchSupplements({
      pageNum: query.pageNum,
      pageSize: query.pageSize,
      status: query.status || undefined,
      keyword: query.keyword || undefined
    })
    rows.value = page.list
    total.value = page.total
  } finally {
    loading.value = false
  }
}

async function loadPending() {
  loading.value = true
  try {
    pendingRows.value = await fetchPendingSupplements()
  } finally {
    loading.value = false
  }
}

async function refresh() {
  await Promise.all([loadPending(), loadAll()])
}

function resetQuery() {
  query.status = ''
  query.keyword = ''
  query.pageNum = 1
  void loadAll()
}

// ------------------------------------------------------------------ 同意 / 拒绝 / 撤回
const submitting = ref(false)
const rejectVisible = ref(false)
const rejectTarget = ref<SupplementRow | null>(null)
const rejectReason = ref('')

async function approve(row: SupplementRow) {
  const proxyTip = row.isProxy ? '' : '（若您不是主报修人，将按代行处理并留痕）'
  try {
    await ElMessageBox.confirm(
      `确认同意补充报修「${row.supplementNo}」并入工单 ${row.orderNo}？${proxyTip}`,
      '同意并入',
      { type: 'warning', confirmButtonText: '同意并入' }
    )
  } catch {
    return
  }
  submitting.value = true
  try {
    const result = await approveSupplement(row.id)
    ElMessage.success(result.isProxy ? `已代行同意（代 ${row.reporterName}）` : '已同意并入')
    await refresh()
  } catch {
    /* 拦截器已提示 */
  } finally {
    submitting.value = false
  }
}

function openReject(row: SupplementRow) {
  rejectTarget.value = row
  rejectReason.value = ''
  rejectVisible.value = true
}

async function submitReject() {
  if (!rejectTarget.value) return
  if (!rejectReason.value.trim()) {
    ElMessage.warning('请填写驳回原因')
    return
  }
  submitting.value = true
  try {
    await rejectSupplement(rejectTarget.value.id, rejectReason.value.trim())
    ElMessage.success('已驳回')
    rejectVisible.value = false
    await refresh()
  } catch {
    /* 拦截器已提示 */
  } finally {
    submitting.value = false
  }
}

async function withdraw(row: SupplementRow) {
  try {
    await ElMessageBox.confirm(`确认撤回补充报修「${row.supplementNo}」？`, '撤回确认', { type: 'warning' })
  } catch {
    return
  }
  try {
    await withdrawSupplement(row.id)
    ElMessage.success('已撤回')
    await refresh()
  } catch {
    /* 拦截器已提示 */
  }
}

const pendingCount = computed(() => pendingRows.value.length)

onMounted(refresh)
</script>

<template>
  <div class="page">
    <el-card shadow="never">
      <el-tabs v-model="activeTab">
        <el-tab-pane :label="`待我处理（${pendingCount}）`" name="pending">
          <el-table v-loading="loading" :data="pendingRows" border stripe>
            <el-table-column prop="supplementNo" label="补充单号" width="170" />
            <el-table-column prop="equipmentName" label="设备" min-width="130" />
            <el-table-column prop="orderNo" label="工单号" width="160" />
            <el-table-column prop="applicantName" label="申请人" width="100" />
            <el-table-column prop="supplementDesc" label="补充说明" min-width="200" show-overflow-tooltip />
            <el-table-column prop="pendingReason" label="待办原因" width="180" />
            <el-table-column prop="createdAt" label="提交时间" width="170" />
            <el-table-column label="操作" width="170" fixed="right">
              <template #default="{ row }">
                <el-button
                  v-if="row.canApprove"
                  link
                  type="success"
                  :loading="submitting"
                  @click="approve(row)"
                >同意</el-button>
                <el-button v-if="row.canReject" link type="danger" @click="openReject(row)">拒绝</el-button>
              </template>
            </el-table-column>
          </el-table>
          <el-empty
            v-if="!loading && !pendingRows.length"
            description="暂无待处理的补充报修"
            :image-size="70"
          />
        </el-tab-pane>

        <el-tab-pane label="全部补充报修" name="all">
          <div class="toolbar">
            <el-input
              v-model="query.keyword"
              placeholder="单号 / 补充说明"
              clearable
              style="width: 220px"
              @keyup.enter="query.pageNum = 1; loadAll()"
            />
            <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 150px">
              <el-option v-for="item in statusOptions" :key="item.value" :label="item.label" :value="item.value" />
            </el-select>
            <el-button type="primary" @click="query.pageNum = 1; loadAll()">查询</el-button>
            <el-button @click="resetQuery">重置</el-button>
          </div>

          <el-table v-loading="loading" :data="rows" border stripe>
            <el-table-column prop="supplementNo" label="补充单号" width="170" />
            <el-table-column prop="equipmentName" label="设备" min-width="130" />
            <el-table-column prop="orderNo" label="工单号" width="160" />
            <el-table-column prop="orderStatusLabel" label="工单状态" width="100" />
            <el-table-column prop="applicantName" label="申请人" width="100" />
            <el-table-column prop="reporterName" label="主报修人" width="100" />
            <el-table-column prop="supplementDesc" label="补充说明" min-width="200" show-overflow-tooltip />
            <el-table-column label="状态" width="150">
              <template #default="{ row }">
                <el-tag :type="statusTag(row.status)" size="small">{{ row.statusLabel }}</el-tag>
                <el-tag v-if="row.isProxy" type="warning" size="small" effect="plain" class="proxy">代行</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="approvedByName" label="处理人" width="100" />
            <el-table-column prop="createdAt" label="提交时间" width="170" />
            <el-table-column label="操作" width="140" fixed="right">
              <template #default="{ row }">
                <el-button v-if="row.canApprove" link type="success" @click="approve(row)">同意</el-button>
                <el-button v-if="row.canReject" link type="danger" @click="openReject(row)">拒绝</el-button>
                <el-button v-if="row.canWithdraw" link type="primary" @click="withdraw(row)">撤回</el-button>
                <span v-if="!row.canApprove && !row.canWithdraw && !row.canReject" class="sub">—</span>
              </template>
            </el-table-column>
          </el-table>

          <div class="pager">
            <el-pagination
              v-model:current-page="query.pageNum"
              v-model:page-size="query.pageSize"
              :total="total"
              :page-sizes="[10, 20, 50]"
              layout="total, sizes, prev, pager, next"
              @current-change="loadAll"
              @size-change="query.pageNum = 1; loadAll()"
            />
          </div>
        </el-tab-pane>
      </el-tabs>
    </el-card>

    <el-dialog v-model="rejectVisible" title="拒绝补充报修" width="460px">
      <el-form label-width="90px">
        <el-form-item label="补充单号">
          <span>{{ rejectTarget?.supplementNo }}</span>
        </el-form-item>
        <el-form-item label="驳回原因" required>
          <el-input v-model="rejectReason" type="textarea" :rows="3" maxlength="200" show-word-limit />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="rejectVisible = false">取消</el-button>
        <el-button type="danger" :loading="submitting" @click="submitReject">确认拒绝</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.toolbar {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 12px;
}
.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 12px;
}
.sub {
  color: #909399;
  font-size: 12px;
}
.proxy {
  margin-left: 4px;
}
</style>
