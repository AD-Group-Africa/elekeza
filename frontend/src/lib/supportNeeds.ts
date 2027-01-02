/** Support needs as the backend names them (auth/SneType.kt), with the words staff and guardians see. */
export const SUPPORT_NEEDS = [
  { value: 'NONE', label: 'No support need recorded' },
  { value: 'DYSLEXIA', label: 'Dyslexia' },
  { value: 'ADHD', label: 'ADHD' },
  { value: 'AUTISM', label: 'Autism' },
  { value: 'INTELLECTUAL_DISABILITY', label: 'Intellectual disability' },
  { value: 'DYSCALCULIA', label: 'Dyscalculia' },
] as const;

export function supportNeedLabel(value: string | null | undefined): string {
  return SUPPORT_NEEDS.find((need) => need.value === (value || 'NONE'))?.label ?? String(value);
}
