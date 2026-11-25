const labels: Record<string, string> = {
  homeland: '故土',
  childhood: '童年',
  parents: '父母',
  schooling: '求学',
  youth: '青春',
  marriage: '成家',
  parenthood: '为人父母',
  career: '职业',
  era: '时代',
  departed: '故人',
  craft: '手艺',
  family_values: '家训',
  unsorted: '未归类',
}

export function themeLabel(theme: string): string {
  return labels[theme] ?? theme
}
