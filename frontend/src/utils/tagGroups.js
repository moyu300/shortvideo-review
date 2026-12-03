export const TAG_GROUPS = {
  CONTENT: [
    { code: 'TOPIC', label: '题材' },
    { code: 'FORMAT', label: '形式' },
    { code: 'OPERATION', label: '运营' },
  ],
  RISK: [
    { code: 'ILLEGAL', label: '违法违规' },
    { code: 'VALUE', label: '价值观导向' },
    { code: 'COPYRIGHT', label: '版权侵权' },
    { code: 'AD', label: '广告导流' },
    { code: 'PRIVACY', label: '信息隐私' },
    { code: 'QUALITY', label: '内容质量' },
    { code: 'ASSIST', label: '审核辅助' },
  ],
}

export const SEVERITY_LABELS = {
  BLOCK: '阻断',
  HIGH: '高',
  MEDIUM: '中',
  LOW: '低',
}

export function groupLabel(type, code) {
  const groups = TAG_GROUPS[type] || []
  return groups.find((group) => group.code === code)?.label || code || '未分组'
}

export function groupTags(tags = [], type = '') {
  const map = new Map()
  for (const tag of tags) {
    const key = tag.groupCode || 'OTHER'
    if (!map.has(key)) map.set(key, [])
    map.get(key).push(tag)
  }
  const order = (TAG_GROUPS[type] || []).map((group) => group.code)
  return [...map.entries()]
    .sort((a, b) => {
      const left = order.indexOf(a[0])
      const right = order.indexOf(b[0])
      return (left < 0 ? 999 : left) - (right < 0 ? 999 : right)
    })
    .map(([code, items]) => ({ code, items }))
}
