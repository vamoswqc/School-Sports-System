<template>
  <div v-if="status === 1 || status === 2" class="management-actions schedule-management-actions">
    <template v-if="status === 1">
      <el-button v-if="canEdit" type="primary" link @click="$emit('edit')">编辑</el-button>
      <el-button v-if="canStart" type="success" link @click="$emit('start')">开始</el-button>
      <el-button type="danger" link @click="$emit('remove')">删除</el-button>
    </template>
    <el-button v-else type="primary" link @click="$emit('complete')">完成</el-button>
  </div>
</template>

<script setup lang="ts">
defineProps<{ status: number; canStart: boolean; canEdit: boolean }>()
defineEmits<{ edit: []; start: []; remove: []; complete: [] }>()
</script>

<style scoped>
.schedule-management-actions {
  gap: 6px 12px;
}
</style>
