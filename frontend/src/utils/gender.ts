/** Normalize backend/legacy gender values into a visual tone without changing the source value. */
export type GenderTone = 'male' | 'female' | ''

export function genderTone(value: unknown): GenderTone {
  const normalized = String(value ?? '').trim().toUpperCase()
  if (['M', '1', 'MALE', '男'].includes(normalized)) return 'male'
  if (['F', '2', 'FEMALE', '女'].includes(normalized)) return 'female'
  return ''
}

export function genderClass(value: unknown): string {
  const tone = genderTone(value)
  return tone ? `is-${tone}` : ''
}

export function genderLabel(value: unknown): string {
  const tone = genderTone(value)
  return tone === 'male' ? '男' : tone === 'female' ? '女' : ''
}

/** All-male/all-female teams follow their tone; mixed teams get the split two-color avatar. */
export function teamGenderClass(genders: unknown[] | null | undefined): string {
  const tones = (genders ?? []).map(genderTone)
  const hasMale = tones.includes('male')
  const hasFemale = tones.includes('female')
  if (hasMale && hasFemale) return 'is-mixed-team'
  if (hasMale) return 'is-male-team'
  if (hasFemale) return 'is-female-team'
  return ''
}
