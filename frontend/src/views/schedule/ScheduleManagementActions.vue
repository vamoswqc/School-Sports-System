<template>
  <div v-if="(status === 1 && (canManage || (canControl && canStart))) || (status === 2 && canControl)"
    class="management-actions schedule-management-actions">
    <template v-if="status === 1">
      <el-button v-if="canManage && canEdit && !published" type="primary" link @click="$emit('edit')">编辑</el-button>
      <el-button v-if="canManage && !published" type="primary" link @click="$emit('publish')">发布</el-button>
      <el-button v-if="canManage && published" link @click="$emit('unpublish')">撤回</el-button>
      <el-button v-if="canManage && !published" type="danger" link @click="$emit('remove')">删除</el-button>
      <el-button v-if="canControl && canStart" type="success" link @click="$emit('start')">开始</el-button>
    </template>
    <el-button v-else-if="status === 2 && canControl" type="primary" link @click="$emit('complete')">完成</el-button>
  </div>
</template>

<script setup lang="ts">
defineProps<{
  status: number
  published: boolean
  canManage: boolean
  canControl: boolean
  canStart: boolean
  canEdit: boolean
}>()
defineEmits<{ edit: []; publish: []; unpublish: []; start: []; remove: []; complete: [] }>()
</script>

<style scoped>
.schedule-management-actions {
  gap: 6px 12px;
}
</style>
