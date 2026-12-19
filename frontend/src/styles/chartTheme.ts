import { registerTheme } from 'echarts/core'

/** Shared palette for every ECharts chart. Text, borders and tooltip styles stay in sync with the app theme. */
export const chartPalette = [
  '#0f766e',
  '#2563a6',
  '#6d4a9e',
  '#b45309',
  '#b42343',
  '#0e7490',
  '#2c7a5a',
  '#64748b',
  '#7c3e6b',
  '#5b6b2f'
] as const

export const chartInk = {
  primary: '#1f2a30',
  regular: '#4e6069',
  secondary: '#566a73',
  muted: '#5f7078',
  border: '#dde3e1',
  grid: '#e8efed',
  surface: '#ffffff'
} as const

export const chartTooltip = {
  backgroundColor: chartInk.surface,
  borderColor: chartInk.border,
  borderWidth: 1,
  padding: [10, 12],
  textStyle: { color: chartInk.primary, fontSize: 12, lineHeight: 20 },
  extraCssText: 'border-radius:10px;box-shadow:0 10px 28px rgba(20,45,42,.12);'
}

export const chartThemeName = 'campus'

registerTheme(chartThemeName, {
  color: [...chartPalette],
  textStyle: { fontFamily: 'Segoe UI, Microsoft YaHei, PingFang SC, sans-serif', color: chartInk.secondary },
  title: { textStyle: { color: chartInk.primary } },
  legend: { icon: 'circle', itemWidth: 8, itemHeight: 8, itemGap: 16, textStyle: { color: chartInk.secondary, fontSize: 12 } },
  tooltip: { ...chartTooltip, confine: true },
  categoryAxis: { axisLine: { lineStyle: { color: chartInk.border } }, axisTick: { show: false }, axisLabel: { color: chartInk.muted }, splitLine: { show: false } },
  valueAxis: { axisLine: { show: false }, axisTick: { show: false }, axisLabel: { color: chartInk.muted }, splitLine: { lineStyle: { color: chartInk.grid, type: 'dashed' } } },
  bar: { barMaxWidth: 18, itemStyle: { borderRadius: [0, 5, 5, 0] } },
  line: { symbolSize: 6, lineStyle: { width: 2.5 } },
  pie: { itemStyle: { borderColor: '#fff', borderWidth: 3, borderRadius: 4 }, label: { color: chartInk.secondary, fontSize: 12 }, labelLine: { lineStyle: { color: '#b8cbc7' } } }
})
