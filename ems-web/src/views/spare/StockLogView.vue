<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { fetchParts, fetchStockLogs } from '@/api/spare'
import type { PartRow, StockLogRow } from '@/types/spare'

const parts = ref<PartRow[]>([])
const loading = ref(false)
const rows = ref<StockLogRow[]>([])
const total = ref(0)
const selectedPart = ref<number | undefined>(undefined)
const page = reactive({ pageNum: 1, pageSize: 20 })

async function load() {
  if (!selectedPart.value) {
    rows.value = []
    total.value = 0
    return
  }
  loading.value = true
  try {
    const result = await fetchStockLogs(selectedPart.value, page.pageNum, page.pageSize)
    rows.value = result.list
    total.value = result.total
  } finally {
    loading.value = false
  }
}

function onPartChange() {
  page.pageNum = 1
  void load()
}

onMounted(async () => {
  const result = await fetchParts({ pageNum: 1, pageSize: 100 })
  parts.value = result.list
  if (parts.value.length) {
    selectedPart.value = parts.value[0].id
    await load()
  }
})
</script>

<template>
  <div class="page">
    <el-card shadow="never">
      <div class="toolbar">
        <el-select
          v-model="selectedPart"
          placeholder="请选择备件"
          filterable
          style="width: 280px"
          @change="onPartChange"
        >
          <el-option
            v-for="part in parts"
            :key="part.id"
            :label="`${part.partNo} ${part.name}`"
            :value="part.id"
          />
        </el-select>
        <span class="sub">库存变化只来自入库、盘盈盘亏与领用出库三条路径</span>
      </div>

      <el-table v-loading="loading" :data="rows" border stripe>
        <el-table-column prop="createdAt" label="时间" width="170" />
        <el-table-column prop="changeTypeLabel" label="类型" width="110" />
        <el-table-column prop="quantity" label="数量" width="80" align="right" />
        <el-table-column label="变动" width="130" align="center">
          <template #default="{ row }">{{ row.beforeQty }} → {{ row.afterQty }}</template>
        </el-table-column>
        <el-table-column prop="operatorName" label="操作人" width="120" />
        <el-table-column prop="remark" label="备注" min-width="200" />
      </el-table>

      <div class="pager">
        <el-pagination
          v-model:current-page="page.pageNum"
          v-model:page-size="page.pageSize"
          :total="total"
          layout="total, prev, pager, next"
          @current-change="load"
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
.sub {
  color: #909399;
  font-size: 12px;
}
</style>
