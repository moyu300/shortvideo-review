<template>
  <div>
    <div class="page-head">
      <div>
        <p class="kicker">TAG LIBRARY · 标签库</p>
        <h2>内容标签与风险标签</h2>
      </div>
      <div class="page-actions">
        <button class="btn ghost sm" type="button" :disabled="loading" @click="load">
          <Icon name="refresh" :size="14" />
          刷新
        </button>
        <button class="btn primary sm" type="button" @click="openCreate">
          <Icon name="plus" :size="14" />
          新建标签
        </button>
      </div>
    </div>

    <div class="tag-tabs">
      <button
        v-for="tab in tabs"
        :key="tab.value"
        class="tag-tab"
        :class="{ active: activeType === tab.value }"
        type="button"
        @click="activeType = tab.value"
      >
        {{ tab.label }}
        <span class="tag-tab-count">{{ countOf(tab.value) }}</span>
      </button>
      <p class="tag-tabs-note">
        {{ activeType === 'CONTENT' ? '用于检索、运营与推荐' : '审核驳回时选择，写入审核记录' }}
      </p>
    </div>

    <div v-if="loading" class="card panel">
      <div class="empty-state">
        <span class="spinner dark" />
        <p>正在读取标签…</p>
      </div>
    </div>
    <div v-else-if="!filtered.length" class="card panel">
      <div class="empty-state" style="padding: 60px 20px">
        <div class="empty-icon"><Icon :name="activeType === 'RISK' ? 'shield' : 'spark'" :size="22" /></div>
        <h4>还没有{{ activeType === 'CONTENT' ? '内容' : '风险' }}标签</h4>
        <p>新建标签后即可在视频上传和审核驳回时使用。</p>
        <button class="btn primary sm" type="button" @click="openCreate">新建标签</button>
      </div>
    </div>
    <div v-else class="tag-group-grid">
      <section v-for="group in groups" :key="group.code" class="card tag-group">
        <header class="tag-group-head">
          <div>
            <p class="kicker">{{ group.code }}</p>
            <h3>{{ groupLabel(activeType, group.code) }}</h3>
          </div>
          <span class="tag-group-count">{{ group.items.length }}</span>
        </header>
        <div class="tag-chip-list">
          <div
            v-for="tag in group.items"
            :key="tag.id"
            class="tag-chip"
            :class="{ disabled: tag.status === 0 }"
          >
            <span class="tag-chip-name">{{ tag.name }}</span>
            <span
              v-if="tag.type === 'RISK' && tag.severity"
              class="severity"
              :class="`severity-${tag.severity.toLowerCase()}`"
            >
              {{ SEVERITY_LABELS[tag.severity] || tag.severity }}
            </span>
            <span v-if="tag.status === 0" class="tag-chip-off">停用</span>
            <div class="tag-chip-actions">
              <button class="icon-btn bare" type="button" title="编辑" @click="openEdit(tag)">
                <Icon name="edit" :size="13" />
              </button>
              <button class="icon-btn bare" type="button" title="删除" @click="askDelete(tag)">
                <Icon name="trash" :size="13" />
              </button>
            </div>
          </div>
        </div>
      </section>
    </div>

    <p class="kicker" style="margin-top: 16px; line-height: 1.8">
      RISK TAGS ARE SNAPSHOTTED INTO REVIEW RECORDS · {{ filtered.length }} TAGS IN VIEW
    </p>

    <ModalShell
      :open="modalOpen"
      :title="editing ? '编辑标签' : '新建标签'"
      kicker="TAG EDITOR"
      width="520px"
      @close="modalOpen = false"
    >
      <div class="form-grid">
        <div class="form-row">
          <div class="field">
            <label>标签类型</label>
            <select v-model="form.type" :disabled="!!editing">
              <option value="CONTENT">内容标签</option>
              <option value="RISK">风险标签</option>
            </select>
          </div>
          <div class="field">
            <label>分组</label>
            <select v-model="form.groupCode">
              <option v-for="group in groupsForType" :key="group.code" :value="group.code">
                {{ group.label }}
              </option>
            </select>
          </div>
        </div>
        <div class="field">
          <label>标签名称</label>
          <input v-model="form.name" placeholder="例如：美食 / 涉黄低俗" />
        </div>
        <div v-if="form.type === 'RISK'" class="form-row">
          <div class="field">
            <label>风险等级</label>
            <select v-model="form.severity">
              <option v-for="(label, value) in SEVERITY_LABELS" :key="value" :value="value">
                {{ label }}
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
        <div class="form-row">
          <div v-if="form.type !== 'RISK'" class="field">
            <label>状态</label>
            <select v-model.number="form.status">
              <option :value="1">启用</option>
              <option :value="0">停用</option>
            </select>
          </div>
          <div class="field">
            <label>排序</label>
            <input v-model.number="form.sort" type="number" min="0" />
          </div>
        </div>
        <p v-if="error" class="form-error">{{ error }}</p>
      </div>
      <template #footer>
        <button class="btn ghost" type="button" @click="modalOpen = false">取消</button>
        <button class="btn primary" type="button" :disabled="saving" @click="submit">
          <span v-if="saving" class="spinner" />
          {{ saving ? '保存中…' : '保存标签' }}
        </button>
      </template>
    </ModalShell>

    <ConfirmModal
      :open="confirmOpen"
      title="删除标签"
      kicker="DESTRUCTIVE ACTION"
      :message="deleteTarget ? `确定删除「${deleteTarget.name}」吗？已关联视频的标签也会一并移除。` : ''"
      confirm-text="删除"
      :loading="deleting"
      @confirm="confirmDelete"
      @cancel="cancelDelete"
    />
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import Icon from '../components/Icon.vue'
import ModalShell from '../components/ModalShell.vue'
import ConfirmModal from '../components/ConfirmModal.vue'
import { createTag, deleteTag, fetchTags, updateTag } from '../api/tags'
import { SEVERITY_LABELS, TAG_GROUPS, groupLabel, groupTags } from '../utils/tagGroups'
import { useToast } from '../composables/useToast'

const toast = useToast()
const tags = ref([])
const loading = ref(false)
const activeType = ref('CONTENT')

const modalOpen = ref(false)
const editing = ref(null)
const saving = ref(false)
const error = ref('')
const form = reactive({
  type: 'CONTENT',
  groupCode: 'TOPIC',
  name: '',
  severity: 'HIGH',
  status: 1,
  sort: 0,
})

const confirmOpen = ref(false)
const deleteTarget = ref(null)
const deleting = ref(false)

const tabs = [
  { value: 'CONTENT', label: '内容标签' },
  { value: 'RISK', label: '风险标签' },
]

const filtered = computed(() => tags.value.filter((tag) => tag.type === activeType.value))
const groups = computed(() => groupTags(filtered.value, activeType.value))
const groupsForType = computed(() => TAG_GROUPS[form.type] || [])

watch(
  () => form.type,
  (type) => {
    if (!groupsForType.value.some((group) => group.code === form.groupCode)) {
      form.groupCode = groupsForType.value[0]?.code || ''
    }
  },
)

function countOf(type) {
  return tags.value.filter((tag) => tag.type === type).length
}

async function load() {
  loading.value = true
  try {
    tags.value = (await fetchTags()) || []
  } catch (e) {
    toast.error(e.message)
  } finally {
    loading.value = false
  }
}

function openCreate() {
  editing.value = null
  form.type = activeType.value
  form.groupCode = TAG_GROUPS[activeType.value]?.[0]?.code || ''
  form.name = ''
  form.severity = 'HIGH'
  form.status = 1
  form.sort = 0
  error.value = ''
  modalOpen.value = true
}

function openEdit(tag) {
  editing.value = tag
  form.type = tag.type
  form.groupCode = tag.groupCode
  form.name = tag.name
  form.severity = tag.severity || 'HIGH'
  form.status = tag.status ?? 1
  form.sort = tag.sort ?? 0
  error.value = ''
  modalOpen.value = true
}

async function submit() {
  error.value = ''
  if (!form.name.trim()) {
    error.value = '标签名称不能为空'
    return
  }
  saving.value = true
  try {
    const payload = {
      type: form.type,
      groupCode: form.groupCode,
      name: form.name.trim(),
      severity: form.type === 'RISK' ? form.severity : null,
      status: Number(form.status),
      sort: Number(form.sort) || 0,
    }
    if (editing.value) await updateTag(editing.value.id, payload)
    else await createTag(payload)
    toast.success(editing.value ? '标签已更新' : '标签已创建')
    modalOpen.value = false
    await load()
  } catch (e) {
    error.value = e.message
  } finally {
    saving.value = false
  }
}

function askDelete(tag) {
  deleteTarget.value = tag
  confirmOpen.value = true
}

function cancelDelete() {
  confirmOpen.value = false
  deleteTarget.value = null
}

async function confirmDelete() {
  if (!deleteTarget.value) return
  deleting.value = true
  try {
    await deleteTag(deleteTarget.value.id)
    toast.success('标签已删除')
    confirmOpen.value = false
    deleteTarget.value = null
    await load()
  } catch (e) {
    toast.error(e.message)
  } finally {
    deleting.value = false
  }
}

onMounted(load)
</script>
