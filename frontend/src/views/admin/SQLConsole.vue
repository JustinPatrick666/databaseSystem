<template>
  <div>
    <div style="font-weight:600;margin-bottom:12px">高级查询（只读 SELECT，管理员专用）</div>

    <el-row :gutter="12">
      <el-col :span="16">
        <div style="display:flex;gap:8px;margin-bottom:8px;align-items:center">
          <el-select v-model="selectedPreset" placeholder="选择预置查询" style="flex:1" @change="applyPreset">
            <el-option v-for="p in presetQueries" :key="p.key" :label="p.label" :value="p.key" />
          </el-select>
          <el-button @click="clear">清空</el-button>
        </div>
        <el-input type="textarea" v-model="sql" :rows="6" placeholder="输入 SELECT 语句"></el-input>
      </el-col>
      <el-col :span="8">
        <div style="display:flex;flex-direction:column">
          <el-form label-position="top">
            <el-form-item label="数据源">
              <el-select v-model="source" placeholder="选择数据源">
                <el-option label="MySQL" value="mysql"></el-option>
                <el-option label="Oracle" value="oracle"></el-option>
                <el-option label="SQL Server" value="sqlserver"></el-option>
              </el-select>
            </el-form-item>
            <el-form-item label="最大返回行数">
              <el-input-number v-model="maxRows" :min="1" :max="5000" :step="100" />
            </el-form-item>
            <el-form-item>
              <el-button type="primary" :loading="loading" @click="run">执行</el-button>
              <el-button @click="clear" style="margin-left:8px">清空</el-button>
            </el-form-item>
          </el-form>
        </div>
      </el-col>
    </el-row>

    <div v-if="error" style="margin-top:8px;color:#f56c6c">{{ error }}</div>

    <div v-if="columns.length" style="margin-top:12px">
      <el-table :data="rows" style="width:100%" :max-height="400">
        <el-table-column v-for="col in columns" :key="col" :prop="col" :label="col">
          <template #default="{ row }">
            <span>{{ normalize(row[col]) }}</span>
          </template>
        </el-table-column>
      </el-table>
    </div>
    
    <el-dialog title="同步状态与日志" :visible.sync="showSyncDialog" width="60%">
      <div v-if="syncStatus">
        <div><strong>上次运行时间：</strong>{{ syncStatus.lastRunAt || '-' }}</div>
        <div><strong>上次运行状态：</strong>{{ syncStatus.lastRunStatus || '-' }}</div>
        <div><strong>cleanupEnabled：</strong>{{ syncStatus.cleanupEnabled ? 'true' : 'false' }}</div>
        <div style="margin-top:12px;font-weight:600">最近审计记录</div>
        <el-table :data="recentSyncAudits" style="width:100%" :max-height="240">
          <el-table-column prop="happenedAt" label="时间">
            <template #default="{ row }">{{ formatTime(row.happenedAt) }}</template>
          </el-table-column>
          <el-table-column prop="source" label="来源"></el-table-column>
          <el-table-column prop="target" label="目标"></el-table-column>
          <el-table-column prop="entityName" label="实体"></el-table-column>
          <el-table-column prop="action" label="操作"></el-table-column>
          <el-table-column prop="count" label="数量"></el-table-column>
          <el-table-column label="详情">
            <template #default="{ row }"><pre style="white-space:pre-wrap;max-height:140px;overflow:auto">{{ row.details || JSON.stringify(row.raw).slice(0,200) }}</pre></template>
          </el-table-column>
        </el-table>
      </div>
      <div v-else>正在加载...</div>
      <span slot="footer" class="dialog-footer">
        <el-button @click="closeSyncDialog">关闭</el-button>
      </span>
    </el-dialog>

    <div style="margin-top:12px;display:flex;gap:8px">
      <el-button type="warning" :loading="syncLoading" @click="triggerSyncNow">手动触发同步</el-button>
      <el-button @click="openSyncDialog">查看上次同步状态/日志</el-button>
      <el-button :loading="cleanupToggleLoading" type="primary" @click="toggleCleanup">切换 cleanupEnabled</el-button>
    </div>
  </div>
</template>

<script>
export default {
  data() {
    return {
      sql: '',
        selectedPreset: null,
        presetQueries: [
          { key: 'users', label: '查询已有用户信息（最近）', sql: "SELECT id AS userId, username, email, created_at FROM users ORDER BY created_at DESC LIMIT 200;" },
          { key: 'low_stock', label: '库存小于10的商品', sql: "SELECT p.product_id AS productId, p.product_name AS productName, i.stock_quantity FROM inventory i ,products p WHERE i.stock_quantity < 10 and i.product_id = p.product_id ORDER BY stock_quantity ASC;" },
          { key: 'today_sales_total', label: '今日销售总额（总金额）', sql: "SELECT DATE(created_at) AS day, SUM(total_amount) AS todaySales FROM orders WHERE DATE(created_at) = CURRENT_DATE;" },
          { key: 'today_orders', label: '今日订单列表', sql: "SELECT order_id AS orderId, user_id AS userId, total_amount, status, created_at FROM orders WHERE DATE(created_at) = CURRENT_DATE ORDER BY created_at DESC LIMIT 200;" },
          { key: 'weekly_summary', label: '近7天订单汇总（按日）', sql: "SELECT DATE(created_at) AS day, COUNT(*) AS orders, SUM(total_amount) AS sales FROM orders WHERE created_at >= CURRENT_DATE - INTERVAL 6 DAY GROUP BY day ORDER BY day;" }
        ],
      source: 'mysql',
      maxRows: 500,
      columns: [],
      rows: [],
      loading: false,
      error: '',
      // sync controls
      syncStatus: null,
      syncLoading: false,
      cleanupToggleLoading: false,
      showSyncDialog: false,
      recentSyncAudits: [],
      auditPage: 0,
      auditSize: 5
    }
  },
  methods: {
    applyPreset(key) {
      const p = (this.presetQueries || []).find(x => x.key === key)
      if (p) this.sql = p.sql
    },
    normalize(val) {
      if (val === null || val === undefined) return ''
      if (typeof val === 'object') {
        // Oracle LOB/binary representation -> try to display bytes or length
        if (val.bytes) return String(val.bytes)
        if (val.length !== undefined) return `[BLOB length=${val.length}]`
        try { return JSON.stringify(val) } catch (e) { return String(val) }
      }
      return String(val)
    },
    clear() {
      this.sql = ''
      this.columns = []
      this.rows = []
      this.error = ''
    },
    async run() {
      this.error = ''
      const s = (this.sql || '').trim()
      if (!s) { this.error = 'SQL 不能为空'; return }
      if (!/^select\s+/i.test(s)) { this.error = '仅允许执行 SELECT 语句'; return }
      this.loading = true
      try {
        const body = { source: this.source, sql: s }
        const res = await this.$api.executeSQL(body, this.maxRows)
        if (res && res.columns && Array.isArray(res.columns)) {
          this.columns = res.columns
          this.rows = Array.isArray(res.rows) ? res.rows : []
        } else {
          this.columns = []
          this.rows = []
          this.error = '后端未返回 columns/rows 格式'
        }
      } catch (err) {
        console.error('sql execute error', err)
        let msg = '执行失败'
        if (err && err.body) {
          if (typeof err.body === 'string') msg = err.body
          else if (err.body.message) msg = err.body.message
          else msg = JSON.stringify(err.body)
        } else if (err && err.message) msg = err.message
        this.error = msg
      } finally {
        this.loading = false
      }
    }
    ,
    async fetchSyncStatus() {
      this.syncLoading = true
      try {
        const st = await this.$api.getSyncStatus()
        // normalize keys (example returns lastRunAt, lastRunStatus, cleanupEnabled)
        if (st) {
          this.syncStatus = {
            lastRunAt: st.lastRunAt || st.last_run_at || st.lastRun || null,
            lastRunStatus: st.lastRunStatus || st.last_run_status || st.status || null,
            cleanupEnabled: !!st.cleanupEnabled
          }
        } else this.syncStatus = null
      } catch (e) {
        console.error('fetchSyncStatus error', e)
        this.syncStatus = null
        this.error = e && e.message ? e.message : String(e)
      } finally {
        this.syncLoading = false
      }
    },
    async triggerSyncNow() {
      this.syncLoading = true
      try {
        const res = await this.$api.triggerSync()
        this.$message.success(typeof res === 'string' ? res : '已触发同步（异步执行）')
        // poll status until not RUNNING or timeout
        const maxAttempts = 30
        let attempts = 0
        while (attempts < maxAttempts) {
          await new Promise(r => setTimeout(r, 2000))
          attempts++
          await this.fetchSyncStatus()
          const s = (this.syncStatus && this.syncStatus.lastRunStatus) || null
          if (!s || s === 'IDLE' || s === 'SUCCEEDED' || (s && s.startsWith('FAILED'))) break
        }
        await this.loadRecentSyncAudits()
      } catch (e) {
        console.error('triggerSync error', e)
        this.$message.error(e && e.message ? e.message : '触发失败')
      } finally {
        this.syncLoading = false
      }
    },
    async toggleCleanup() {
      if (!this.syncStatus) await this.fetchSyncStatus()
      const enabled = !!(this.syncStatus && this.syncStatus.cleanupEnabled)
      this.cleanupToggleLoading = true
      try {
        const res = await this.$api.setSyncCleanup(!enabled)
        // backend may return string like "cleanupEnabled=true"
        const msg = typeof res === 'string' ? res : JSON.stringify(res)
        this.$message.success(msg)
        await this.fetchSyncStatus()
      } catch (e) {
        console.error('toggleCleanup error', e)
        this.$message.error(e && e.message ? e.message : '切换失败')
      } finally {
        this.cleanupToggleLoading = false
      }
    },
    async loadRecentSyncAudits() {
      try {
        const res = await this.$api.getSyncAudit({ page: 0, size: this.auditSize })
        let items = []
        if (res && res.content) items = res.content
        else if (Array.isArray(res)) items = res
        // normalize common fields
        this.recentSyncAudits = (items || []).map(it => ({
          happenedAt: it.happenedAt || it.happened_at || it.timestamp || it.createdAt || null,
          source: it.source || null,
          target: it.target || null,
          entityName: it.entityName || it.entity_name || it.entity || null,
          action: it.action || null,
          count: it.count || 0,
          details: it.details || it.message || null,
          raw: it
        }))
      } catch (e) {
        console.error('loadRecentSyncAudits error', e)
      }
    },
    formatTime(t) {
      if (!t) return '-'
      try {
        const d = new Date(t)
        if (isNaN(d)) return String(t)
        return d.toLocaleString()
      } catch (e) { return String(t) }
    },
    openSyncDialog() {
      this.showSyncDialog = true
      this.fetchSyncStatus()
      this.loadRecentSyncAudits()
    },
    closeSyncDialog() { this.showSyncDialog = false }
  }
}
</script>

<style scoped>
</style>
