<template>
  <svg
    class="sport-glyph"
    :width="size" :height="size" viewBox="0 0 24 24"
    fill="none" stroke="currentColor" :stroke-width="strokeWidth"
    stroke-linecap="round" stroke-linejoin="round"
    aria-hidden="true" focusable="false"
  >
    <use :href="`${sprite}#glyph-${glyph}`" />
  </svg>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import sprite from '@/assets/sport-glyphs.svg'

const props = withDefaults(defineProps<{
  name?: string
  type?: string
  size?: number | string
  strokeWidth?: number
}>(), { size: 24, strokeWidth: 1.8 })

const rules: [string, RegExp][] = [
  ['basketball', /篮球|basketball/i],
  ['football', /足球|football/i],
  ['volleyball', /排球|volleyball/i],
  ['badminton', /羽毛球|badminton/i],
  ['tabletennis', /乒乓球|table.?tennis/i],
  ['badminton', /网球|tennis/i],
  ['hurdle', /跨栏|hurdle/i],
  ['swim', /游泳|swimming/i],
  ['wave', /水上|龙舟|water|dragon/i],
  ['tug', /拔河|tug/i],
  ['rope', /跳绳|rope/i],
  ['track', /田径|track/i],
  ['field', /田赛|跳高|跳远|铅球|标枪|铁饼|field/i],
  ['run', /径赛|跑步|短跑|长跑|中长跑|马拉松|竞走|接力|run/i],
  ['football', /球类|球/i],
  ['flag', /其他|other/i]
]

const glyph = computed(() => {
  const source = `${props.name ?? ''} ${props.type ?? ''}`.trim()
  return rules.find(([, pattern]) => pattern.test(source))?.[0] ?? 'flag'
})
</script>

<style scoped>
.sport-glyph { display: block; flex: none; }
</style>
