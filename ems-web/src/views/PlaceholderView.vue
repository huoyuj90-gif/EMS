<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'

const route = useRoute()

const title = computed(() => (route.meta.title as string) || '功能模块')
const milestone = computed(() => (route.meta.milestone as string) || '后续里程碑')
</script>

<template>
  <div class="page-card placeholder">
    <el-empty :description="`${title} 将在 ${milestone} 交付`">
      <p class="note">
        M0 只交付工程骨架与登录占位。页面结构、字段与交互以
        <strong>docs/design/05-页面与交互设计.md</strong> 为准，接口以
        <strong>docs/design/03-接口设计.md</strong> 为准。
      </p>
    </el-empty>
  </div>
</template>

<style scoped>
.placeholder {
  min-height: 420px;
  display: flex;
  align-items: center;
  justify-content: center;
}

.note {
  max-width: 460px;
  margin: 0 auto;
  font-size: 12px;
  line-height: 1.9;
  color: #6b7280;
  text-align: center;
}
</style>
