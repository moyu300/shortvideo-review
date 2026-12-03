function sortCategories(a, b) {
  return (a.sort ?? 0) - (b.sort ?? 0) || (a.id ?? 0) - (b.id ?? 0)
}

export function buildCategoryIndex(list = []) {
  const nodes = new Map()
  for (const item of list) {
    nodes.set(item.id, { ...item, children: [] })
  }

  const roots = []
  for (const node of nodes.values()) {
    const parentId = node.parentId ?? 0
    const parent = parentId ? nodes.get(parentId) : null
    if (parent && parent.id !== node.id) {
      parent.children.push(node)
    } else {
      roots.push(node)
    }
  }

  const pathById = new Map()
  const flatOrdered = []
  const seen = new Set()

  const walk = (items, depth, parentPath) => {
    items.sort(sortCategories)
    for (const node of items) {
      if (seen.has(node.id)) continue
      seen.add(node.id)
      const path = [...parentPath, node.name]
      pathById.set(node.id, path.join(' / '))
      flatOrdered.push({ ...node, depth, path: path.join(' / ') })
      walk(node.children, depth + 1, path)
    }
  }

  walk(roots, 0, [])

  // 处理父分类缺失或数据成环的节点，至少让它们可见
  for (const node of nodes.values()) {
    if (!seen.has(node.id)) {
      walk([node], 0, [])
    }
  }

  return { roots, pathById, flatOrdered }
}
