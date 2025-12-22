<template>
  <div>
    <div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:12px">
      <div style="font-weight:600">异常数据检测与同步审计</div>
      <div style="display:flex;gap:8px;align-items:center">
        <div style="text-align:right;font-size:12px;color:#666">
          <div>当前时间：{{ nowDisplay }}</div>
        </div>
      </div>
    </div>

    <el-card style="margin-bottom:12px">
      <div style="display:flex;gap:24px;align-items:center">
        <div><strong>上次同步时间：</strong>{{ syncStatus?.lastRunAt || '-' }}</div>
        <div><strong>同步状态：</strong><el-tag type="info">{{ syncStatus?.lastRunStatus || '-' }}</el-tag></div>
        <div><strong>cleanupEnabled：</strong>{{ syncStatus?.cleanupEnabled ? 'true' : 'false' }}</div>
        <div style="margin-left:auto;display:flex;gap:8px">
          <el-button type="warning" :loading="triggerLoading" @click="triggerSync">立即同步</el-button>
            <el-button :loading="toggleLoading" @click="toggleCleanup">切换 cleanup</el-button>
            <el-button :loading="statusLoading" @click="fetchSyncStatus">刷新状态</el-button>
          <el-button :loading="eventsLoading" @click="loadAllEvents">查看全部事件</el-button>
        </div>
      </div>
    </el-card>

    <el-table :data="events" style="width:100%;margin-top:12px">
      <el-table-column prop="happenedAt" label="时间" width="180">
        <template #default="{ row }">{{ formatTime(row.happenedAt) }}</template>
      </el-table-column>
      <el-table-column prop="source" label="来源" width="120" />
      <el-table-column prop="target" label="目标" width="140" />
      <el-table-column prop="entityName" label="实体" width="140" />
      <el-table-column prop="action" label="操作" width="140" />
      <el-table-column prop="count" label="数量" width="90" />
      <el-table-column prop="details" label="详情">
        <template #default="{ row }"><pre style="white-space:pre-wrap;max-height:120px;overflow:auto">{{ row.details }}</pre></template>
      </el-table-column>
      <el-table-column label="操作" width="140">
        <template #default="{ row }">
          <el-button size="mini" type="success" :disabled="row.acknowledged" @click="ackEvent(row)">{{ row.acknowledged ? '已阅' : '标记已阅' }}</el-button>
        </template>
      </el-table-column>
    </el-table>

    <div style="display:flex;justify-content:center;margin-top:12px">
      <el-pagination background :page-size="pageSize" :current-page.sync="page" :total="total" layout="prev, pager, next" @current-change="(p)=>onPageChange(p)" />
    </div>
  </div>
</template>

<script>
export default {
  data() {
    return {
      // sync state and events
      syncStatus: null,
      now: null,
      events: [],
      page: 1,
      pageSize: 10,
      total: 0,
      triggerLoading: false,
      toggleLoading: false,
      eventsLoading: false
      ,statusLoading: false
    }
  },
  async created() {
    this.now = new Date().toISOString()
    await this.fetchSyncStatus()
    await this.loadEvents()
    // refresh current time every 30s
    this._nowTimer = setInterval(() => { this.now = new Date().toISOString() }, 30000)
  },
  beforeUnmount() {
    if (this._nowTimer) clearInterval(this._nowTimer)
  },
  computed: {
    nowDisplay() {
      try { return new Date(this.now).toLocaleString() } catch (e) { return this.now }
    }
  },
  methods: {
    formatTime(t) {
      if (!t) return '-'
      try { return new Date(t).toLocaleString() } catch (e) { return String(t) }
    },
    async fetchSyncStatus() {
      this.statusLoading = true
      try {
        const st = await this.$api.getSyncStatus()
        if (st) {
          this.syncStatus = {
            lastRunAt: st.lastRunAt || st.last_run_at || null,
            lastRunStatus: st.lastRunStatus || st.last_run_status || st.status || null,
            cleanupEnabled: st.cleanupEnabled === undefined ? !!st.cleanup_enabled : !!st.cleanupEnabled,
            now: st.now || null
          }
        } else this.syncStatus = null
      } catch (e) {
        console.error('fetchSyncStatus', e)
        this.syncStatus = null
        this.$message.error(e && e.message ? e.message : '获取同步状态失败')
      } finally {
        this.statusLoading = false
      }
    },
    async triggerSync() {
      this.triggerLoading = true
      try {
        const res = await this.$api.triggerSync()
        this.$message.success(typeof res === 'string' ? res : '已触发同步')
        // poll status a few times
        for (let i=0;i<20;i++) {
          await new Promise(r => setTimeout(r, 2000))
          await this.fetchSyncStatus()
          const s = this.syncStatus && this.syncStatus.lastRunStatus
          if (!s || s === 'SUCCEEDED' || (s && String(s).startsWith('FAILED'))) break
        }
        await this.loadEvents()
      } catch (e) {
        console.error('triggerSync', e)
        this.$message.error(e && e.message ? e.message : '触发失败')
      } finally {
        this.triggerLoading = false
      }
    },
    async toggleCleanup() {
      this.toggleLoading = true
      try {
        const enabled = !(this.syncStatus && this.syncStatus.cleanupEnabled)
        const res = await this.$api.setSyncCleanup(enabled)
        this.$message.success(typeof res === 'string' ? res : '已切换')
        await this.fetchSyncStatus()
      } catch (e) {
        console.error('toggleCleanup', e)
        this.$message.error(e && e.message ? e.message : '切换失败')
      } finally {
        this.toggleLoading = false
      }
    },
    async loadEvents(page = 0) {
      this.eventsLoading = true
      try {
        const res = await this.$api.getSyncEvents({ page, size: this.pageSize })
        let items = []
        if (res && res.content) {
          items = res.content
          this.total = res.totalElements || res.total || items.length
        } else if (Array.isArray(res)) {
          items = res
          this.total = items.length
        }
        this.events = (items || []).map(it => ({ ...it }))
        this.page = (page || 0) + 1
      } catch (e) {
        console.error('loadEvents', e)
        this.events = []
        this.total = 0
        this.$message.error(e && e.message ? e.message : '获取事件失败')
      } finally {
        this.eventsLoading = false
      }
    },
    async loadAllEvents() {
      this.eventsLoading = true
      try {
        const res = await this.$api.getAllSyncEvents()
        this.events = Array.isArray(res) ? res : []
        this.total = this.events.length
        this.page = 1
      } catch (e) {
        console.error('loadAllEvents', e)
        this.events = []
        this.total = 0
        this.$message.error(e && e.message ? e.message : '获取全部事件失败')
      } finally {
        this.eventsLoading = false
      }
    },
    async ackEvent(row) {
      try {
        const res = await this.$api.ackSyncEvent(row.id)
        if (typeof res === 'string' && res.toLowerCase().includes('ack')) {
          row.acknowledged = true
          this.$message.success('已标记为已阅')
        } else {
          row.acknowledged = true
        }
      } catch (e) {
        console.error('ackEvent', e)
        this.$message.error(e && e.message ? e.message : '标记已阅失败')
      }
    },
    onPageChange(p) { this.loadEvents(p-1) }
  }
}
</script>

<style scoped>
</style>
