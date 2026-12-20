<script setup lang="ts">
import { computed } from 'vue'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()

const milestones = [
  {
    code: 'M0',
    name: '工程骨架',
    scope: '父 POM + 9 模块、通用层、鉴权拦截、前端脚手架、登录与主布局',
    status: '已完成'
  },
  {
    code: 'M1',
    name: '系统管理与设备台账',
    scope: '用户 / 车间 / 字典、位置树、设备台账与二维码、AC-01~03',
    status: '已完成'
  },
  {
    code: 'M2',
    name: '报修与工单',
    scope: '设备锁、报修、状态机、排班、自动派工、AC-04~08',
    status: '待启动'
  },
  {
    code: 'M3',
    name: '备件与补充报修',
    scope: '备件领用、通知、确认驳回、补充报修代行、AC-09~15',
    status: '待启动'
  },
  {
    code: 'M4',
    name: '报表与部署',
    scope: '统计口径、巡检任务、种子数据、Nginx + systemd 部署、AC-16~19',
    status: '待启动'
  }
]

const todos = computed(() => {
  if (auth.isAdmin) {
    return ['M2：报修单与工单列表', 'M2：值班排班与自动派工', 'M4：统计报表与部署']
  }
  if (auth.user?.role === 'EQUIP_MANAGER') {
    return ['M2：设备状态与停机登记', 'M2：值班排班与人工派工', 'M2：工单超时监控']
  }
  if (auth.user?.role === 'TECHNICIAN') {
    return ['M2：我的工单与接单', 'M3：报完成与备件领用', 'M3：缺件标记']
  }
  if (auth.isSupervisor) {
    return ['M2：本车间报修单查看', 'M3：工单确认 / 驳回', 'M3：补充报修代行审批']
  }
  return ['M2：H5 扫码报修', 'M2：我的报修与撤销', 'M3：补充报修提交']
})
</script>

<template>
  <div class="dashboard">
    <div class="page-card welcome">
      <div>
        <h2 class="page-title">你好，{{ auth.displayName }}</h2>
        <p class="page-desc">
          {{ auth.roleLabel }}<template v-if="auth.isSupervisor">（生产主管）</template>
          · 所属车间：{{ auth.deptName }}
        </p>
      </div>
      <el-tag type="success" effect="plain">M1 已完成 · 下一步 M2</el-tag>
    </div>

    <div class="grid">
      <div class="page-card">
        <h3 class="card-title">当前身份</h3>
        <el-descriptions :column="1" size="small">
          <el-descriptions-item label="账号">{{ auth.user?.username }}</el-descriptions-item>
          <el-descriptions-item label="角色">{{ auth.roleLabel }}</el-descriptions-item>
          <el-descriptions-item label="车间">{{ auth.deptName }}</el-descriptions-item>
          <el-descriptions-item label="主管标记">
            {{ auth.isSupervisor ? '是（仅可审本车间）' : '否' }}
          </el-descriptions-item>
        </el-descriptions>
      </div>

      <div class="page-card">
        <h3 class="card-title">按角色的近期任务</h3>
        <ul class="todo-list">
          <li v-for="item in todos" :key="item">{{ item }}</li>
        </ul>
      </div>
    </div>

    <div class="page-card">
      <h3 class="card-title">里程碑</h3>
      <el-table :data="milestones" size="small" border>
        <el-table-column prop="code" label="阶段" width="80" />
        <el-table-column prop="name" label="内容" width="180" />
        <el-table-column prop="scope" label="范围" />
        <el-table-column prop="status" label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="row.status === '已完成' ? 'success' : row.status === '进行中' ? 'warning' : 'info'"
              effect="plain" size="small">
              {{ row.status }}
            </el-tag>
          </template>
        </el-table-column>
      </el-table>
      <p class="hint">
        验收口径见 docs/design/06-开发任务拆分.md；接口契约见 docs/design/03-接口设计.md。
      </p>
    </div>
  </div>
</template>

<style scoped>
.dashboard {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.welcome {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(320px, 1fr));
  gap: 16px;
}

.card-title {
  margin: 0 0 12px;
  font-size: 14px;
  font-weight: 600;
}

.todo-list {
  margin: 0;
  padding-left: 18px;
  line-height: 2;
  font-size: 13px;
  color: #374151;
}

.hint {
  margin: 12px 0 0;
  font-size: 12px;
  color: #9ca3af;
}
</style>
