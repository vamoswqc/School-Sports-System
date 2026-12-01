<template>
  <div class="formatted-news">
    <template v-for="(block, index) in blocks" :key="index">
      <h3 v-if="block.heading">{{ block.lines[0] }}</h3>
      <ul v-else-if="block.list">
        <li v-for="(line, itemIndex) in block.lines" :key="itemIndex">
          <template v-for="(part, partIndex) in splitBold(line)" :key="partIndex">
            <strong v-if="part.bold">{{ part.text }}</strong><template v-else>{{ part.text }}</template>
          </template>
        </li>
      </ul>
      <p v-else>
        <template v-for="(part, partIndex) in splitBold(block.lines[0])" :key="partIndex">
          <strong v-if="part.bold">{{ part.text }}</strong><template v-else>{{ part.text }}</template>
        </template>
      </p>
    </template>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'

const props = defineProps<{ content?: string }>()
const blocks = computed(() => {
  const result: { lines: string[]; list: boolean; heading: boolean }[] = []
  for (const line of (props.content || '').split(/\r?\n/)) {
    if (line.startsWith('- ')) {
      const previous = result.at(-1)
      if (previous?.list) previous.lines.push(line.slice(2))
      else result.push({ lines: [line.slice(2)], list: true, heading: false })
    } else {
      result.push({ lines: [line.startsWith('## ') ? line.slice(3) : line],
        list: false, heading: line.startsWith('## ') })
    }
  }
  return result
})

function splitBold(line: string) {
  return line.split(/(\*\*[^*]+\*\*)/).map((part, index) => ({
    text: index % 2 ? part.slice(2, -2) : part,
    bold: index % 2 === 1
  }))
}
</script>

<style scoped>
.formatted-news {
  overflow-wrap: anywhere;
  white-space: pre-wrap;
  line-height: 1.65;
}

p {
  margin: 0 0 0.5em;
  min-height: 1em;
}

h3, ul {
  margin: 0 0 0.65em;
}
</style>
