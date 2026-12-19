<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { api } from '../api'
import { hasAdminToken, setAdminToken } from '../api/client'
import type { CollectTask } from '../types'
import { formatDateTime, statusLabel } from '../utils/format'
import EmptyState from '../components/EmptyState.vue'

const authenticated = ref(hasAdminToken()), tokenInput = ref(''), connecting = ref(false), loginError = ref('')
const tab = ref<'overview' | 'tasks' | 'logs' | 'rules' | 'config'>('overview')
const overview = ref<any>({}), tasks = ref<any>({ list: [], total: 0 }), logs = ref<any>({ list: [], total: 0 })
const rules = ref<any[]>([]), config = ref<any[]>([]), configDraft = reactive<Record<string, any>>({})
const loading = ref(false), selectedTask = ref<any>(), detailOpen = ref(false), triggerOpen = ref(false)
const taskFilter = reactive({ type: '', status: '', page: 1, pageSize: 20 })
const logFilter = reactive({ taskNo: '', level: '', stage: '', page: 1, pageSize: 20 })
const trigger = reactive({ type: 'TRENDING_WEEKLY', limit: 30, windowDays: 30, pages: 2, force: false })
const ruleForm = reactive({ categoryKey: 'ai', ruleType: 'TOPIC', ruleValue: '', priority: 100, weight: 1, enabled: true })
const tabs = [
  { key: 'overview', label: '数据总览' }, { key: 'tasks', label: '采集任务' }, { key: 'logs', label: '采集日志' },
  { key: 'rules', label: '分类规则' }, { key: 'config', label: '系统配置' },
]
const taskTypes = ['ALL_STARS_SEARCH', 'NEW_REPOS_SEARCH', 'TRENDING_WEEKLY', 'STAR_HISTORY', 'RANKING_RECALC', 'DAILY_DIGEST']
const taskStatuses = ['PENDING', 'RUNNING', 'SUCCESS', 'PARTIAL_SUCCESS', 'FAILED', 'CANCELLED']
const secretCount = computed(() => config.value.filter(item => item.secret && item.value).length)

async function connect() {
  if (!tokenInput.value.trim()) { loginError.value = '请输入管理端访问令牌'; return }
  setAdminToken(tokenInput.value.trim()); connecting.value = true; loginError.value = ''
  try { await api.adminOverview(); authenticated.value = true; tokenInput.value = ''; await loadTab() }
  catch (e: any) { loginError.value = e.message; setAdminToken('') }
  finally { connecting.value = false }
}
function logout() { setAdminToken(''); authenticated.value = false }
async function loadOverview() { overview.value = await api.adminOverview() }
async function loadTasks() { tasks.value = await api.adminTasks({ type: taskFilter.type || undefined, status: taskFilter.status || undefined, page: taskFilter.page, pageSize: taskFilter.pageSize }) }
async function loadLogs() { logs.value = await api.adminLogs({ taskNo: logFilter.taskNo || undefined, level: logFilter.level || undefined, stage: logFilter.stage || undefined, page: logFilter.page, pageSize: logFilter.pageSize }) }
async function loadRules() { rules.value = await api.adminRules() }
async function loadConfig() {
  config.value = await api.adminConfig()
  Object.keys(configDraft).forEach(key => delete configDraft[key])
  config.value.forEach(item => configDraft[item.key] = item.value)
}

async function loadTab() {
  loading.value = true
  try {
    if (tab.value === 'overview') await loadOverview()
    else if (tab.value === 'tasks') await loadTasks()
    else if (tab.value === 'logs') await loadLogs()
    else if (tab.value === 'rules') await loadRules()
    else await loadConfig()
  } catch (e: any) {
    if (e.status === 401) { authenticated.value = false; setAdminToken('') }
    else ElMessage.error(e.message)
  } finally { loading.value = false }
}
async function switchTab(next: string) { tab.value = next as any; await loadTab() }
async function openTask(id: number) { selectedTask.value = await api.adminTask(id); detailOpen.value = true }
async function retryTask(task: CollectTask) {
  await ElMessageBox.confirm(`重试任务 ${task.taskNo}？`, '确认重试', { type: 'warning' })
  await api.adminRetry(task.id); ElMessage.success('任务已重新进入队列'); await loadTasks()
}
async function cancelTask(task: CollectTask) {
  await ElMessageBox.confirm(`取消待执行任务 ${task.taskNo}？`, '确认取消', { type: 'warning' })
  await api.adminCancel(task.id); ElMessage.success('任务已取消'); await loadTasks()
}
async function confirmTrigger() {
  const params: Record<string, any> = {}
  if (trigger.type === 'TRENDING_WEEKLY') params.languages = ['']
  if (trigger.type === 'STAR_HISTORY') { params.limit = trigger.limit; params.pages = trigger.pages }
  if (trigger.type === 'NEW_REPOS_SEARCH') params.windowDays = trigger.windowDays
  if (trigger.type === 'DAILY_DIGEST') { params.topN = 10; params.force = trigger.force }
  await ElMessageBox.confirm(`手动触发 ${trigger.type}？该操作会真实访问 GitHub 并消耗 API 配额。`, '确认触发采集', { type: 'warning', confirmButtonText: '确认触发' })
  await api.adminTrigger(trigger.type, params); triggerOpen.value = false; ElMessage.success('采集任务已创建'); taskFilter.page = 1; await loadTasks()
}
async function createRule() {
  if (!ruleForm.ruleValue.trim()) { ElMessage.warning('规则值不能为空'); return }
  await api.adminCreateRule({ ...ruleForm })
  ruleForm.ruleValue = ''; ElMessage.success('分类规则已保存'); await loadRules()
}
async function toggleRule(rule: any) { await api.adminUpdateRule(rule.id, { enabled: !rule.enabled }); await loadRules() }
async function deleteRule(rule: any) { await ElMessageBox.confirm('删除该分类规则？', '确认删除', { type: 'warning' }); await api.adminDeleteRule(rule.id); await loadRules() }
async function recalculate() { const result = await api.adminRecalculateCategories(); ElMessage.success(`已重算 ${result.affected} 个仓库`) }
async function saveConfig() {
  const payload: Record<string, any> = {}
  config.value.forEach(item => { if (configDraft[item.key] !== item.value) payload[item.key] = configDraft[item.key] })
  await api.adminUpdateConfig(payload); ElMessage.success('配置已更新'); await loadConfig()
}
onMounted(async () => { if (authenticated.value) await loadTab() })
</script>

<template>
  <div class="admin-page">
    <section v-if="!authenticated" class="admin-gate">
      <div class="gate-card">
        <div class="gate-mark">OR</div><span class="section-index">ADMIN CONSOLE</span>
        <h1>进入管理工作台</h1><p>管理接口需要独立的访问令牌。令牌仅保存在当前页面内存，刷新后需要重新输入。</p>
        <form @submit.prevent="connect"><label for="admin-token">Admin token</label><input id="admin-token" v-model="tokenInput" type="password" autocomplete="off" placeholder="输入部署时设置的 ADMIN_TOKEN"><p v-if="loginError" class="form-error">{{ loginError }}</p><button class="button primary" :disabled="connecting">{{ connecting ? '正在验证…' : '验证并进入' }}</button></form>
        <small>该字段不是 GitHub Token。GitHub 凭据始终只保存在后端。</small>
      </div>
    </section>
    <template v-else>
      <div class="admin-topbar"><div class="page-container"><div><span class="section-index">OPENRADAR / CONTROL ROOM</span><h1>数据工作台</h1></div><div><span class="live-indicator"></span>后端已连接<button class="text-button" @click="logout">退出</button></div></div></div>
      <div class="page-container admin-layout">
        <nav class="admin-tabs"><button v-for="item in tabs" :key="item.key" :class="{ active: tab === item.key }" @click="switchTab(item.key)">{{ item.label }}</button></nav>

        <section v-if="tab === 'overview'" class="admin-panel">
          <div class="admin-section-head"><div><span class="section-index">OVERVIEW</span><h2>数据运行概况</h2></div><button class="button secondary" @click="loadOverview">刷新</button></div>
          <div class="admin-stat-grid">
            <article><span>已收录仓库</span><strong>{{ (overview.repositoryCount || 0).toLocaleString() }}</strong><small>当前有效主数据</small></article>
            <article><span>今日更新</span><strong>{{ (overview.todayUpdated || 0).toLocaleString() }}</strong><small>按平台时区自然日</small></article>
            <article><span>History 覆盖</span><strong>{{ (overview.historyCovered || 0).toLocaleString() }}</strong><small>近 30 天存在完整官方日值</small></article>
            <article><span>24h 任务成功率</span><strong>{{ overview.taskSuccessRate24h == null ? '—' : `${Math.round(overview.taskSuccessRate24h * 100)}%` }}</strong><small>包含部分成功</small></article>
            <article><span>最近 Trending</span><strong class="stat-date">{{ overview.trendingLastSuccessAt ? formatDateTime(overview.trendingLastSuccessAt) : '暂无' }}</strong><small>页面解析成功的最近时间</small></article>
            <article><span>GitHub Token</span><strong class="stat-status">{{ overview.githubTokenConfigured ? '已配置' : '未配置' }}</strong><small>凭据不会返回到浏览器</small></article>
          </div>
          <div class="quota-row">
            <article v-for="(quota, name) in overview.rateLimits" :key="name"><div><span>{{ String(name).toUpperCase() }} API</span><small>剩余配额</small></div><strong>{{ quota.remaining ?? '—' }}</strong><span>/ {{ quota.limit ?? '—' }}</span><small>{{ quota.resetAt ? `重置于 ${quota.resetAt}` : '等待首次请求响应头' }}</small></article>
          </div>
        </section>

        <section v-else-if="tab === 'tasks'" class="admin-panel">
          <div class="admin-section-head"><div><span class="section-index">COLLECTION</span><h2>采集任务</h2></div><button class="button primary" @click="triggerOpen = true">＋ 手动触发</button></div>
          <div class="admin-filters"><select v-model="taskFilter.type" @change="taskFilter.page = 1; loadTasks()"><option value="">全部类型</option><option v-for="type in taskTypes" :key="type">{{ type }}</option></select><select v-model="taskFilter.status" @change="taskFilter.page = 1; loadTasks()"><option value="">全部状态</option><option v-for="status in taskStatuses" :key="status" :value="status">{{ statusLabel(status) }}</option></select><button class="text-button" @click="loadTasks">刷新</button></div>
          <div class="admin-table-wrap"><table class="admin-table"><thead><tr><th>任务编号</th><th>类型</th><th>状态</th><th>进度</th><th>开始时间</th><th>耗时</th><th>操作</th></tr></thead><tbody><tr v-for="task in tasks.list" :key="task.id"><td><button class="link-button" @click="openTask(task.id)">{{ task.taskNo }}</button></td><td class="mono">{{ task.taskType }}</td><td><span class="status-dot" :class="task.taskStatus.toLowerCase()">{{ statusLabel(task.taskStatus) }}</span></td><td>{{ task.successCount }} / {{ task.totalCount }}<small v-if="task.failedCount" class="failure-count">失败 {{ task.failedCount }}</small></td><td>{{ task.startedAt ? formatDateTime(task.startedAt) : '—' }}</td><td>{{ task.finishedAt && task.startedAt ? `${Math.max(0, Math.round((new Date(task.finishedAt).getTime() - new Date(task.startedAt).getTime()) / 1000))}s` : '—' }}</td><td><button v-if="['FAILED','PARTIAL_SUCCESS','CANCELLED'].includes(task.taskStatus)" class="text-button" @click="retryTask(task)">重试</button><button v-if="task.taskStatus === 'PENDING'" class="text-button danger" @click="cancelTask(task)">取消</button><button class="text-button" @click="openTask(task.id)">详情</button></td></tr></tbody></table></div>
          <EmptyState v-if="!loading && !tasks.list.length" title="暂无采集任务" description="手动触发一个任务，或开启后端定时采集。"/>
          <div v-if="tasks.total > tasks.pageSize" class="simple-pagination"><button :disabled="taskFilter.page <= 1" @click="taskFilter.page--; loadTasks()">←</button><span>{{ taskFilter.page }} / {{ Math.ceil(tasks.total / tasks.pageSize) }}</span><button :disabled="taskFilter.page >= Math.ceil(tasks.total / tasks.pageSize)" @click="taskFilter.page++; loadTasks()">→</button></div>
        </section>

        <section v-else-if="tab === 'logs'" class="admin-panel">
          <div class="admin-section-head"><div><span class="section-index">AUDIT TRAIL</span><h2>采集日志</h2></div></div>
          <form class="admin-filters" @submit.prevent="logFilter.page = 1; loadLogs()"><input v-model="logFilter.taskNo" placeholder="任务编号"><select v-model="logFilter.level"><option value="">全部级别</option><option>INFO</option><option>WARN</option><option>ERROR</option></select><input v-model="logFilter.stage" placeholder="阶段，如 SEARCH"><button class="button secondary">查询</button></form>
          <div class="admin-table-wrap"><table class="admin-table"><thead><tr><th>时间</th><th>任务</th><th>级别</th><th>阶段</th><th>消息</th><th>HTTP</th></tr></thead><tbody><tr v-for="log in logs.list" :key="log.id"><td>{{ formatDateTime(log.createdAt) }}</td><td class="mono">{{ log.taskNo }}</td><td><span class="log-level" :class="log.logLevel.toLowerCase()">{{ log.logLevel }}</span></td><td class="mono">{{ log.stage }}</td><td class="log-message">{{ log.message }}</td><td>{{ log.httpStatus || '—' }}</td></tr></tbody></table></div>
          <EmptyState v-if="!loading && !logs.list.length" title="暂无匹配日志" description="调整任务编号、级别或阶段后重试。"/>
        </section>

        <section v-else-if="tab === 'rules'" class="admin-panel">
          <div class="admin-section-head"><div><span class="section-index">CLASSIFICATION</span><h2>分类规则</h2><p>顺序固定为 Topic → Language → Keyword，同类型按 priority 升序。</p></div><button class="button secondary" @click="recalculate">重算全部仓库分类</button></div>
          <form class="rule-form" @submit.prevent="createRule"><select v-model="ruleForm.categoryKey"><option>ai</option><option>frontend</option><option>backend</option><option>developer-tools</option><option>data</option><option>devops</option><option>languages</option><option>security</option><option>other</option></select><select v-model="ruleForm.ruleType"><option>TOPIC</option><option>LANGUAGE</option><option>KEYWORD</option></select><input v-model="ruleForm.ruleValue" placeholder="规则值，例如 kubernetes"><input v-model.number="ruleForm.priority" type="number" min="1" title="优先级"><input v-model.number="ruleForm.weight" type="number" min="0" max="1" step="0.05" title="置信度权重"><button class="button primary">添加规则</button></form>
          <div class="admin-table-wrap"><table class="admin-table"><thead><tr><th>分类</th><th>类型</th><th>规则值</th><th>优先级</th><th>权重</th><th>状态</th><th>操作</th></tr></thead><tbody><tr v-for="rule in rules" :key="rule.id"><td>{{ rule.categoryName }} <small class="mono">{{ rule.categoryKey }}</small></td><td class="mono">{{ rule.ruleType }}</td><td class="mono">{{ rule.ruleValue }}</td><td>{{ rule.priority }}</td><td>{{ rule.weight }}</td><td>{{ rule.enabled ? '启用' : '停用' }}</td><td><button class="text-button" @click="toggleRule(rule)">{{ rule.enabled ? '停用' : '启用' }}</button><button class="text-button danger" @click="deleteRule(rule)">删除</button></td></tr></tbody></table></div>
        </section>

        <section v-else class="admin-panel">
          <div class="admin-section-head"><div><span class="section-index">CONFIGURATION</span><h2>系统配置</h2><p>密钥仅显示掩码并在后端使用 AES-GCM 加密；环境变量中的 GitHub Token 优先于数据库。</p></div><button class="button primary" @click="saveConfig">保存变更</button></div>
          <div v-if="secretCount" class="security-note"><b>已配置 {{ secretCount }} 个密钥</b><span>留空或保持掩码不会覆盖现有值。浏览器不接收明文。</span></div>
          <form class="config-grid" @submit.prevent="saveConfig"><label v-for="item in config" :key="item.key"><span>{{ item.key }}<i v-if="item.secret">SECRET</i></span><small>{{ item.description }}</small><input v-model="configDraft[item.key]" :type="item.secret ? 'password' : 'text'" :placeholder="item.secret && item.value ? '••••••••（保持不变）' : '未配置'" autocomplete="off"></label><button class="button primary config-save-mobile">保存变更</button></form>
        </section>
      </div>

      <Transition name="fade"><div v-if="detailOpen" class="modal-backdrop" @click.self="detailOpen = false"><div class="task-drawer"><button class="modal-close" @click="detailOpen = false">×</button><span class="section-index">TASK DETAIL</span><h2>{{ selectedTask?.task.taskNo }}</h2><div class="task-detail-summary"><span>{{ selectedTask?.task.taskType }}</span><b>{{ statusLabel(selectedTask?.task.taskStatus) }}</b><span>成功 {{ selectedTask?.task.successCount }} · 失败 {{ selectedTask?.task.failedCount }}</span></div><p v-if="selectedTask?.task.errorMessage" class="form-error">{{ selectedTask.task.errorMessage }}</p><div class="task-log-list"><div v-for="log in selectedTask?.logs" :key="log.id"><span>{{ formatDateTime(log.createdAt) }}</span><b :class="log.logLevel.toLowerCase()">{{ log.logLevel }}</b><code>{{ log.stage }}</code><p>{{ log.message }}</p></div></div></div></div></Transition>
      <Transition name="fade"><div v-if="triggerOpen" class="modal-backdrop" @click.self="triggerOpen = false"><div class="confirm-modal"><button class="modal-close" @click="triggerOpen = false">×</button><span class="section-index">MANUAL TRIGGER</span><h2>触发采集任务</h2><label>任务类型<select v-model="trigger.type"><option v-for="type in taskTypes" :key="type">{{ type }}</option></select></label><label v-if="trigger.type === 'STAR_HISTORY'">候选仓库数量<input v-model.number="trigger.limit" type="number" min="1" max="200"></label><label v-if="trigger.type === 'STAR_HISTORY'">每仓库最多页数<input v-model.number="trigger.pages" type="number" min="1" max="10"></label><label v-if="trigger.type === 'NEW_REPOS_SEARCH'">时间窗口<select v-model.number="trigger.windowDays"><option :value="7">7 天</option><option :value="30">30 天</option><option :value="90">90 天</option></select></label><label v-if="trigger.type === 'DAILY_DIGEST'" class="checkbox-label"><input v-model="trigger.force" type="checkbox">即使今日已推送，也重新生成并发送</label><p>手动任务会真实调用 GitHub 或重算本地榜单。确认前不会改变采集状态。</p><button class="button primary" @click="confirmTrigger">确认并触发</button></div></div></Transition>
    </template>
  </div>
</template>
