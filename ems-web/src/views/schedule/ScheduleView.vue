<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import { fetchTechnicians } from '@/api/meta'
import { copyWeek, createDuties, deleteDuty, fetchDuties, type DutyRow } from '@/api/schedule'
import type { MetaUser } from '@/types/system'

const auth = useAuthStore()
const canEdit = computed(() => auth.user?.role === 'EQUIP_MANAGER')

const loading = ref(false)
const duties = ref<DutyRow[]>([])
const technicians = ref<MetaUser[]>([])
const weekStart = ref(startOfWeek(new Date()))

function startOfWeek(date: Date): Date {
  const d = new Date(date)
  const day = (d.getDay() + 6) % 7 // 周一 = 0
  d.setDate(d.getDate() - day)
  d.setHours(0, 0, 0, 0)
  return d
}

function fmt(date: Date): string {
  const y = date.getFullYear()
  const m = `${date.getMonth() + 1}`.padStart(2, '0')
  const d = `${date.getDate()}`.padStart(2, '0')
  return `${y}-${m}-${d}`
}

const todayStr = fmt(new Date())

const days = computed(() =>
  Array.from({ length: 7 }, (_, index) => {
    const date = new Date(weekStart.value)
    date.setDate(date.getDate() + index)
    const key = fmt(date)
    return {
      key,
      date,
      weekday: ['周一', '周二', '周三', '周四', '周五', '周六', '周日'][index],
      label: `${date.getMonth() + 1}-${`${date.getDate()}`.padStart(2, '0')}`,
      isToday: key === todayStr,
      isPast: key < todayStr,
      items: duties.value.filter((item) => item.dutyDate === key)
    }
  })
)

const rangeLabel = computed(() => `${fmt(days.value[0].date)} ~ ${fmt(days.value[6].date)}`)
const todayCount = computed(() => duties.value.filter((item) => item.dutyDate === todayStr).length)

async function load() {
  loading.value = true
  try {
    duties.value = await fetchDuties(fmt(days.value[0].date), fmt(days.value[6].date))
  } finally {
    loading.value = false
  }
}

function shiftWeek(offset: number) {
  const next = new Date(weekStart.value)
  next.setDate(next.getDate() + offset * 7)
  weekStart.value = next
  void load()
}

function backToThisWeek() {
  weekStart.value = startOfWeek(new Date())
  void load()
}

// ------------------------------------------------------------------ 单人新增
const addVisible = ref(false)
const addDate = ref('')
const addForm = reactive({ technicianIds: [] as number[], remark: '' })
const submitting = ref(false)

function openAdd(dateKey: string) {
  addDate.value = dateKey
  addForm.technicianIds = []
  addForm.remark = ''
  addVisible.value = true
}

async function submitAdd() {
  if (!addForm.technicianIds.length) {
    ElMessage.warning('请选择技术员')
    return
  }
  submitting.value = true
  try {
    await createDuties(addDate.value, addForm.technicianIds, addForm.remark)
    ElMessage.success('排班已保存')
    addVisible.value = false
    await load()
  } catch {
    /* 拦截器已提示（同日重复为 400） */
  } finally {
    submitting.value = false
  }
}

// ------------------------------------------------------------------ 批量排班
const batchVisible = ref(false)
const batchForm = reactive({ startDate: '', endDate: '', technicianIds: [] as number[] })

function openBatch() {
  batchForm.startDate = fmt(days.value[0].date)
  batchForm.endDate = fmt(days.value[6].date)
  batchForm.technicianIds = []
  batchVisible.value = true
}

async function submitBatch() {
  if (!batchForm.startDate || !batchForm.endDate || !batchForm.technicianIds.length) {
    ElMessage.warning('请选择日期区间与技术员')
    return
  }
  submitting.value = true
  let created = 0
  try {
    const start = new Date(`${batchForm.startDate}T00:00:00`)
    const end = new Date(`${batchForm.endDate}T00:00:00`)
    for (let d = new Date(start); d <= end; d.setDate(d.getDate() + 1)) {
      try {
        await createDuties(fmt(d), batchForm.technicianIds)
        created += batchForm.technicianIds.length
      } catch {
        /* 单日重复跳过，继续后续日期 */
      }
    }
    ElMessage.success(`已提交 ${created} 条排班（重复日期已跳过）`)
    batchVisible.value = false
    await load()
  } finally {
    submitting.value = false
  }
}

// ------------------------------------------------------------------ 删除 / 复制
async function remove(row: DutyRow) {
  try {
    await deleteDuty(row.id)
    ElMessage.success('已删除')
    await load()
  } catch {
    /* 拦截器已提示 */
  }
}

const copyVisible = ref(false)
const copyForm = reactive({ toWeekStart: '' })

function openCopy() {
  const next = new Date(weekStart.value)
  next.setDate(next.getDate() + 7)
  copyForm.toWeekStart = fmt(next)
  copyVisible.value = true
}

async function submitCopy() {
  submitting.value = true
  try {
    const result = await copyWeek(fmt(weekStart.value), copyForm.toWeekStart)
    ElMessage.success(`已复制 ${result.inserted} 条，跳过 ${result.skipped} 条`)
    copyVisible.value = false
    await load()
  } catch {
    /* 拦截器已提示 */
  } finally {
    submitting.value = false
  }
}

onMounted(async () => {
  if (canEdit.value) {
    technicians.value = await fetchTechnicians()
  }
  await load()
})
</script>

<template>
  <div v-loading="loading" class="schedule">
    <el-card shadow="never">
      <template #header>
        <div class="header">
          <div class="header-left">
            <span class="range">{{ rangeLabel }}</span>
            <el-tag :type="todayCount > 0 ? 'success' : 'danger'" :effect="todayCount > 0 ? 'plain' : 'dark'">
              {{ todayCount > 0 ? `今日值班 ${todayCount} 人` : '今日无人值班' }}
            </el-tag>
          </div>
          <div class="header-right">
            <el-button @click="shiftWeek(-1)">‹ 上周</el-button>
            <el-button @click="backToThisWeek">本周</el-button>
            <el-button @click="shiftWeek(1)">下周 ›</el-button>
            <template v-if="canEdit">
              <el-button type="primary" @click="openBatch">批量排班</el-button>
              <el-button @click="openCopy">按周复制</el-button>
            </template>
          </div>
        </div>
      </template>

      <div class="week-grid">
        <div
          v-for="day in days"
          :key="day.key"
          class="day-cell"
          :class="{ today: day.isToday, past: day.isPast }"
        >
          <div class="day-head">
            <span class="weekday">{{ day.weekday }}</span>
            <span class="date">{{ day.label }}</span>
            <el-tag v-if="day.isToday" size="small" type="success" effect="dark">今日</el-tag>
          </div>
          <div class="day-body">
            <div v-for="item in day.items" :key="item.id" class="duty-item">
              <span class="tech-name">{{ item.technicianName }}</span>
              <el-button
                v-if="canEdit && !day.isPast"
                link
                type="danger"
                size="small"
                @click="remove(item)"
              >
                ×
              </el-button>
            </div>
            <div v-if="!day.items.length" class="empty">（无）</div>
          </div>
          <div v-if="canEdit && !day.isPast" class="day-foot">
            <el-button link type="primary" @click="openAdd(day.key)">＋ 排班</el-button>
          </div>
          <div v-else-if="day.isPast" class="day-foot sub">过去日期只读</div>
        </div>
      </div>
      <div class="tip sub">
        排班决定自动派工范围：当日无值班人员时，报修工单保持「待派工」并通知设备管理员。
      </div>
    </el-card>

    <el-dialog v-model="addVisible" :title="`排班 · ${addDate}`" width="420px">
      <el-form label-width="80px">
        <el-form-item label="技术员" required>
          <el-select v-model="addForm.technicianIds" multiple placeholder="可多选" style="width: 100%">
            <el-option v-for="item in technicians" :key="item.id" :label="item.realName" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="addForm.remark" maxlength="100" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="addVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitAdd">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="batchVisible" title="批量排班" width="460px">
      <el-form label-width="90px">
        <el-form-item label="日期区间" required>
          <el-date-picker
            v-model="batchForm.startDate"
            type="date"
            value-format="YYYY-MM-DD"
            placeholder="开始"
            style="width: 140px"
          />
          <span class="mx">~</span>
          <el-date-picker
            v-model="batchForm.endDate"
            type="date"
            value-format="YYYY-MM-DD"
            placeholder="结束"
            style="width: 140px"
          />
        </el-form-item>
        <el-form-item label="技术员" required>
          <el-select v-model="batchForm.technicianIds" multiple placeholder="可多选" style="width: 100%">
            <el-option v-for="item in technicians" :key="item.id" :label="item.realName" :value="item.id" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="batchVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitBatch">提交</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="copyVisible" title="按周复制" width="420px">
      <el-form label-width="100px">
        <el-form-item label="源周">
          <span>{{ fmt(weekStart) }} 起 7 天</span>
        </el-form-item>
        <el-form-item label="目标周起始日" required>
          <el-date-picker v-model="copyForm.toWeekStart" type="date" value-format="YYYY-MM-DD" style="width: 160px" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="copyVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitCopy">复制</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.header-left {
  display: flex;
  align-items: center;
  gap: 10px;
}
.range {
  font-size: 16px;
  font-weight: 600;
}
.week-grid {
  display: grid;
  grid-template-columns: repeat(7, minmax(0, 1fr));
  gap: 8px;
}
.day-cell {
  border: 1px solid #ebeef5;
  border-radius: 6px;
  min-height: 190px;
  display: flex;
  flex-direction: column;
  background: #fff;
}
.day-cell.today {
  border-color: #67c23a;
  box-shadow: 0 0 0 1px #b3e19d inset;
}
.day-cell.past {
  background: #fafafa;
  color: #a8abb2;
}
.day-head {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 8px;
  border-bottom: 1px dashed #ebeef5;
  font-size: 13px;
}
.weekday {
  font-weight: 600;
}
.date {
  color: #909399;
}
.day-body {
  flex: 1;
  padding: 8px;
}
.duty-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 4px 6px;
  margin-bottom: 4px;
  background: #f5f7fa;
  border-radius: 4px;
  font-size: 13px;
}
.tech-name {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.empty {
  color: #c0c4cc;
  font-size: 13px;
}
.day-foot {
  border-top: 1px dashed #ebeef5;
  padding: 4px 8px;
  text-align: center;
}
.sub {
  color: #909399;
  font-size: 12px;
}
.tip {
  margin-top: 12px;
}
.mx {
  margin: 0 6px;
}
</style>
