<template>
  <div>
    <div class="page-head">
      <div>
        <p class="kicker">TAXONOMY · 分类体系</p>
        <h2>多级分类与树缓存</h2>
      </div>
      <div class="page-actions">
        <button class="btn ghost sm" type="button" :disabled="loading" @click="load">
          <Icon name="refresh" :size="14" />
          刷新
        </button>
        <button class="btn primary sm" type="button" @click="openCreate(0)">
          <Icon name="plus" :size="14" />
          新建根分类
        </button>
      </div>
    </div>

    <section class="card panel" style="padding: 0">
      <div v-if="loading" class="empty-state">
        <span class="spinner dark" />
        <p>正在读取分类树…</p>
      </div>
      <div v-else-if="rows.length" class="tree-list">
        <div
          v-for="row in rows"
          :key="row.id"
          class="tree-row"
          :style="{ paddingLeft: `${12 + row.depth * 26}px` }"
        >
          <div class="tree-indent">
            <button
              class="tree-toggle"
              :class="{ open: expanded.has(row.id), placeholder: !row.hasChildren }"
              type="button"
              :aria-label="expanded.has(row.id) ? '收起' : '展开'"
              @click="toggle(row.id)"
            >
              <Icon name="chevron" :size="14" />
            </button>
            <span v-if="row.depth > 0" class="tree-branch">└</span>
          </div>

          <span class="tree-name">{{ row.name }}</span>

          <div class="tree-meta">
            <span class="tree-level">L{{ row.level }}</span>
            <span class="tree-level">{{ row.status === 1 ? '启用' : '停用' }}</span>
            <span class="tree-level">sort {{ row.sort }}</span>
            <div class="tree-actions">
              <button class="icon-btn" type="button" title="添加子分类" @click="openCreate(row.id)">
                <Icon name="plus" :size="14" />
              </button>
              <button class="icon-btn" type="button" title="编辑" @click="openEdit(row)">
                <Icon name="edit" :size="14" />
              </button>
              <button class="icon-btn" type="button" title="删除" @click="askDelete(row)">
                <Icon name="trash" :size="14" />
              </button>
            </div>
          </div>
        </div>
      </div>
      <div v-else class="empty-state" style="padding: 60px 20px">
        <div class="empty-icon"><Icon name="layers" :size="22" /></div>
        <h4>还没有分类</h4>
        <p>先建一个根分类，再往下扩展子分类。</p>
        <button class="btn primary sm" type="button" @click="openCreate(0)">新建根分类</button>
      </div>
    </section>

    <p class="kicker" style="margin-top: 14px; line-height: 1.8">
      TREE CACHED IN REDIS · category:tree · TTL 30 MIN
    </p>

    <ModalShell
      :open="modalOpen"
      :title="editing ? '编辑分类' : '新建分类'"
      kicker="CATEGORY EDITOR"
      width="520px"
      @close="modalOpen = false"
    >
      <div class="form-grid">
        <div class="field">
          <label>分类名称</label>
          <input v-model="form.name" placeholder="例如：电影 / 音乐 / 生活" />
        </div>
        <div class="form-row">
          <div class="field">
            <label>父分类</label>
            <select v-model.number="form.parentId">
              <option :value="0">根分类</option>
              <option v-for="item in parentOptions" :key="item.id" :value="item.id">
                {{ '　'.repeat(item.depth) }}{{ item.name }}
              </option>
            </select>
          </div>
          <div class="field">
            <label>状态</label>
            <select v-model.number="form.status">
              <option :value="1">启用</option>
              <option :value="0">停用</option>
            </select>
          </div>
        </div>
        <div class="field">
          <label>排序</label>
          <input v-model.number="form.sort" type="number" min="0" />
        </div>
        <p v-if="error" class="form-error">{{ error }}</p>
      </div>
      <template #footer>
        <button class="btn ghost" type="button" @click="modalOpen = false">取消</button>
        <button class="btn primary" type="button" :disabled="saving" @click="submit">
          <span v-if="saving" class="spinner" />
          {{ saving ? '保存中…' : '保存分类' }}
        </button>
      </template>
    </ModalShell>

    <ConfirmModal
      :open="confirmOpen"
      title="删除分类"
      kicker="DESTRUCTIVE ACTION"
      :message="deleteTarget ? `确定删除「${deleteTarget.name}」吗？有子分类或关联视频时无法删除。` : ''"
      confirm-text="删除"
      :loading="deleting"
      @confirm="confirmDelete"
      @cancel="cancelDelete"
    />
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import Icon from '../components/Icon.vue'
import ModalShell from '../components/ModalShell.vue'
import ConfirmModal from '../components/ConfirmModal.vue'
import {
  createCategory,
  deleteCategory,
  fetchCategories,
  fetchTree,
  updateCategory,
} from '../api/categories'
import { useToast } from '../composables/useToast'

const toast = useToast()
const tree = ref([])
const flat = ref([])
const expanded = ref(new Set())
const loading = ref(false)

const modalOpen = ref(false)
const editing = ref(null)
const saving = ref(false)
const error = ref('')
const form = reactive({ name: '', parentId: 0, sort: 0, status: 1 })

const confirmOpen = ref(false)
const deleteTarget = ref(null)
const deleting = ref(false)

const rows = computed(() => {
  const result = []
  const walk = (nodes, depth, parentVisible) => {
    for (const node of nodes) {
      const hasChildren = !!(node.children && node.children.length)
      if (parentVisible) {
        result.push({ ...node, depth, hasChildren })
      }
      walk(node.children || [], depth + 1, parentVisible && expanded.value.has(node.id))
    }
  }
  walk(tree.value, 0, true)
  return result
})

const parentOptions = computed(() => {
  const byId = new Map(flat.value.map((item) => [item.id, item]))
  const excluded = editing.value ? descendantIds(editing.value.id) : new Set()
  return [...flat.value]
    .filter((item) => !excluded.has(item.id))
    .map((item) => {
      let depth = 0
      let parent = item.parentId
      const guard = new Set()
      while (parent && byId.has(parent) && !guard.has(parent) && depth < 8) {
        guard.add(parent)
        depth += 1
        parent = byId.get(parent).parentId
      }
      return { ...item, depth }
    })
    .sort((a, b) => (a.sort ?? 0) - (b.sort ?? 0) || a.id - b.id)
})

function descendantIds(id) {
  const ids = new Set([id])
  let changed = true
  while (changed) {
    changed = false
    for (const item of flat.value) {
      if (ids.has(item.parentId) && !ids.has(item.id)) {
        ids.add(item.id)
        changed = true
      }
    }
  }
  return ids
}

function collectIds(nodes, target = new Set()) {
  for (const node of nodes) {
    target.add(node.id)
    collectIds(node.children || [], target)
  }
  return target
}

async function load() {
  loading.value = true
  try {
    const [treeData, flatData] = await Promise.all([fetchTree(), fetchCategories()])
    tree.value = treeData || []
    flat.value = flatData || []
    expanded.value = collectIds(tree.value)
  } catch (e) {
    toast.error(e.message)
  } finally {
    loading.value = false
  }
}

function toggle(id) {
  const next = new Set(expanded.value)
  if (next.has(id)) next.delete(id)
  else next.add(id)
  expanded.value = next
}

function openCreate(parentId) {
  editing.value = null
  form.name = ''
  form.parentId = Number(parentId) || 0
  form.sort = 0
  form.status = 1
  error.value = ''
  modalOpen.value = true
}

function openEdit(node) {
  editing.value = node
  form.name = node.name
  form.parentId = node.parentId ?? 0
  form.sort = node.sort ?? 0
  form.status = node.status ?? 1
  error.value = ''
  modalOpen.value = true
}

async function submit() {
  error.value = ''
  if (!form.name.trim()) {
    error.value = '分类名称不能为空'
    return
  }
  saving.value = true
  try {
    const payload = {
      name: form.name.trim(),
      parentId: Number(form.parentId) || 0,
      sort: Number(form.sort) || 0,
      status: Number(form.status),
    }
    if (editing.value) await updateCategory(editing.value.id, payload)
    else await createCategory(payload)
    toast.success(editing.value ? '分类已更新' : '分类已创建')
    modalOpen.value = false
    await load()
  } catch (e) {
    error.value = e.message
  } finally {
    saving.value = false
  }
}

function askDelete(node) {
  if (node.children?.length) {
    toast.error('请先删除子分类')
    return
  }
  deleteTarget.value = node
  confirmOpen.value = true
}

async function confirmDelete() {
  if (!deleteTarget.value) return
  deleting.value = true
  try {
    await deleteCategory(deleteTarget.value.id)
    toast.success('分类已删除')
    confirmOpen.value = false
    deleteTarget.value = null
    await load()
  } catch (e) {
    toast.error(e.message)
  } finally {
    deleting.value = false
  }
}

function cancelDelete() {
  confirmOpen.value = false
  deleteTarget.value = null
}

onMounted(load)
</script>

<style scoped>
.tree-row .tree-actions {
  opacity: 0;
  transition: opacity 0.16s ease;
}

.tree-row:hover .tree-actions {
  opacity: 1;
}

@media (max-width: 760px) {
  .tree-row .tree-actions {
    opacity: 1;
  }
}
</style>
