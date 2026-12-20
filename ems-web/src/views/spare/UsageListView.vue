<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { fetchUsages, fetchParts } from '@/api/spare'
import type { PartRow, UsageRow } from '@/types/spare'

const loading = ref(false)
const rows = ref<UsageRow[]>([])
const total = ref(0)
const parts = ref<PartRow[]>([])

const query = reactive({
  workOrderId: undefined as number | undefined,
  partId: undefined as number | undefined,
  dateRange: [] as string[],
  pageNum: 1,
  pageSize: 10
})

async function load() {
  loading.value = true
  try {
    const page = await fetchUsages({
      pageNum: query.pageNum,
      pageSize: query.pageSize,
      workOrderId: query.workOrderId,
      partId: query.partId,
      startDate: query.dateRange?.[0],
      endDate: query.dateRange?.[1]
    })
    rows.value = page.list
    total.value = page.total
  } finally {
    loading.value = false
  }
}

function resetQuery() {
  query.workOrderId = undefined
  query.partId = undefined
  query.dateRange = []
  query.pageNum = 1
  void load()
}

onMounted(async () => {
  const page = await fetchParts({ pageNum: 1, pageSize: 100 })
  parts.value = page.list
  await load()
})
</script>

<template>
  <div class="page">
    <el-card shadow="never">
      <div class="toolbar">
        <el-input-number
          v-model="query.workOrderId"
          :min="1"
          :controls="false"
          placeholder="工单 ID"
          style="width: 120px"
        />
        <el-select v-model="query.partId" placeholder="全部备件" clearable filterable style="width: 200px">
          <el-option v-for="part in parts" :key="part.id" :label="part.name" :value="part.id" />
        </el-select>
        <el-date-picker
          v-model="query.dateRange"
          type="daterange"
          value-format="YYYY-MM-DD"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
          style="width: 260px"
        />
        <el-button type="primary" @click="query.pageNum = 1; load()">查询</el-button>
        <el-button @click="resetQuery">重置</el-button>
      </div>

      <el-table v-loading="loading" :data="rows" border stripe>
        <el-table-column prop="usedAt" label="领用时间" width="170" />
        <el-table-column prop="workOrderNo" label="工单号" width="170" />
        <el-table-column prop="partNo" label="备件编号" width="110" />
        <el-table-column prop="partName" label="备件名称" min-width="140" />
        <el-table-column prop="spec" label="规格" min-width="120" />
        <el-table-column prop="quantity" label="数量" width="80" align="right" />
        <el-table-column prop="unitPrice" label="单价" width="90" align="right" />
        <el-table-column prop="amount" label="金额" width="100" align="right" />
        <el-table-column prop="usedByName" label="领用人" width="110" />
      </el-table>

      <div class="pager">
        <el-pagination
          v-model:current-page="query.pageNum"
          v-model:page-size="query.pageSize"
          :total="total"
          :page-sizes="[10, 20, 50]"
          layout="total, sizes, prev, pager, next"
          @current-change="load"
          @size-change="query.pageNum = 1; load()"
        />
      </div>
    </el-card>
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
</style>
