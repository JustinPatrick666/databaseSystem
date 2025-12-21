<template>
  <div>
    <el-row :gutter="20">
      <el-col :span="6" v-for="card in cards" :key="card.title">
        <el-card>
          <div style="display:flex;justify-content:space-between;align-items:center">
            <div>
              <div style="color:#909399">{{ card.title }}</div>
              <div style="font-size:20px;font-weight:600">{{ card.value }}</div>
            </div>
            <div style="font-size:28px" v-html="card.icon"></div>
          </div>
        </el-card>
      </el-col>
    </el-row>

    <el-card style="margin-top:16px">
      <div style="font-weight:600;margin-bottom:12px">近期7日订单趋势</div>
      <div style="display:flex;align-items:center;margin-bottom:8px">
        <el-radio-group v-model="metricMode" size="small" @change="onMetricChange">
          <el-radio-button label="count">按订单数</el-radio-button>
          <el-radio-button label="sales">按销售额</el-radio-button>
        </el-radio-group>
        <div style="margin-left:12px;color:#909399;font-size:12px">切换查看统计口径</div>
      </div>

      <div v-if="_recentOrders && _recentOrders.length">
        <div class="chart-wrap" ref="chartRef" style="position:relative">
          <svg :width="420" :height="220" viewBox="0 0 320 120">
            <rect x="0" y="0" width="320" height="120" fill="#fff" />
            <g transform="translate(20,10)">
              <g v-for="(v,i) in _recentOrders" :key="i">
                <rect
                  :x="i*40"
                  :y="110 - (v / chartMax)*90"
                  :width="24"
                  :height="(v / chartMax)*90"
                  fill="#409EFF"
                  @mousemove="showTooltip($event, v, i)"
                  @mouseleave="hideTooltip"
                />
                <text :x="i*40 + 12" y="115" font-size="10" text-anchor="middle" fill="#333">{{ getDayLabel(i) }}</text>
              </g>
            </g>
          </svg>
          <div v-if="tooltip.show" class="chart-tooltip" :style="tooltip.style">{{ tooltip.text }}</div>
        </div>
      </div>
      <div v-else>暂无数据</div>
    </el-card>
    
    <el-card style="margin-top:16px">
      <div style="font-weight:600;margin-bottom:12px">同步审计</div>
      <div v-if="auditLoading">加载中...</div>
      <div v-else>
        <el-table :data="auditItems" style="width:100%" :max-height="300">
          <el-table-column prop="happenedAt" label="时间">
            <template #default="{ row }">{{ formatTime(row.happenedAt) }}</template>
          </el-table-column>
          <el-table-column prop="source" label="来源" />
          <el-table-column prop="target" label="目标" />
          <el-table-column prop="entityName" label="实体" />
          <el-table-column prop="action" label="操作" />
          <el-table-column prop="count" label="数量" />
          <el-table-column label="详情">
            <template #default="{ row }"><pre style="white-space:pre-wrap;max-height:140px;overflow:auto">{{ row.details || JSON.stringify(row.raw).slice(0,200) }}</pre></template>
          </el-table-column>
        </el-table>

        <div style="margin-top:8px;text-align:right">
          <el-pagination
            background
            :page-size="auditSize"
            :current-page.sync="auditPage"
            :total="auditTotal"
            @current-change="onAuditPageChange"
            layout="prev, pager, next"
          />
        </div>
      </div>
    </el-card>
  </div>
</template>

<script>
export default {
  data() {
    return {
      cards: [
        { title: '今日订单数', value: '-', icon: '🧾' },
        { title: '今日销售额', value: '-', icon: '💰' },
        { title: '新增用户数', value: '-', icon: '👥' },
        { title: '库存预警商品', value: '-', icon: '⚠️' }
      ],
      loading: false,
      error: null,
      _recentOrders: [],
      _allOrders: [],
      metricMode: 'count', // 'count' or 'sales'
      tooltip: { show: false, text: '', style: {} },
      timer: null
      ,
      // audit
      auditItems: [],
      auditPage: 0,
      auditSize: 10,
      auditTotal: 0,
      auditLoading: false
    }
  },
  async created() { await this.loadStats(); this.timer = setInterval(() => this.loadStats(), 60000) },
  async mounted() { await this.loadAudit(this.auditPage) },
  beforeUnmount() { if (this.timer) clearInterval(this.timer) },
  methods: {
    isToday(dt) {
      if (!dt) return false
      const d = new Date(dt)
      const now = new Date()
      return d.getFullYear() === now.getFullYear() && d.getMonth() === now.getMonth() && d.getDate() === now.getDate()
    },
    fmtMoney(v) { if (v === null || v === undefined) return '-'; return '¥' + Number(v).toFixed(2) },
    async loadStats() {
      this.loading = true
      this.error = null
      try {
        // fetch admin orders: iterate pages until we have all orders covering the last 7 days
        const pageSize = 100
        let page = 0
        let orders = []
        const cutoff = new Date()
        cutoff.setHours(0,0,0,0)
        cutoff.setDate(cutoff.getDate() - 6) // include today and previous 6 days
        while (true) {
          const ordersPage = await this.$api.listAdminOrders({ page, size: pageSize, sort: 'createdAt,desc' })
          let pageItems = []
          if (!ordersPage) break
          if (ordersPage.content) pageItems = ordersPage.content
          else if (Array.isArray(ordersPage)) pageItems = ordersPage
          if (!pageItems || !pageItems.length) break
          orders = orders.concat(pageItems)
          // check the oldest item in this page (last element because sorted desc)
          const last = pageItems[pageItems.length - 1]
          const lastCreated = last && (last.createdAt || last.created_date || last.created)
          if (!lastCreated) {
            // cannot determine, stop to avoid infinite loop
            break
          }
          const lastDate = new Date(lastCreated)
          if (lastDate < cutoff) {
            // we've fetched beyond the 7-day window
            break
          }
          // if page has fewer items than pageSize, no more pages
          if (pageItems.length < pageSize) break
          page++
        }

        const todayOrders = (orders || []).filter(o => this.isToday(o.createdAt))
        const todayOrderCount = todayOrders.length
        const todaySales = todayOrders.reduce((s, o) => s + Number(o.totalAmount || o.total || 0), 0)

        // fetch users and count created today
        let usersRes = await this.$api.listUsers()
        let users = []
        if (usersRes && usersRes.content) users = usersRes.content
        else if (Array.isArray(usersRes)) users = usersRes
        const todayUsers = (users || []).filter(u => this.isToday(u.createdAt))
        const todayUserCount = todayUsers.length

        // fetch inventories and count warnings (stockQuantity < 10)
        let invs = await this.$api.listInventories()
        let inventories = Array.isArray(invs) ? invs : (invs && invs.content ? invs.content : [])
        const warnCount = (inventories || []).filter(i => Number(i.stockQuantity || i.qty || 0) < 10).length

        // update cards
        const icons = {
          orders: `<svg width="36" height="36" viewBox="0 0 24 24" fill="none" xmlns="http://www.w3.org/2000/svg"><path d="M3 6H21" stroke="#409EFF" stroke-width="2" stroke-linecap="round"/><path d="M3 12H21" stroke="#67C23A" stroke-width="2" stroke-linecap="round"/><path d="M3 18H21" stroke="#E6A23C" stroke-width="2" stroke-linecap="round"/></svg>`,
          money: `<svg width="36" height="36" viewBox="0 0 24 24" fill="none" xmlns="http://www.w3.org/2000/svg"><circle cx="12" cy="12" r="9" stroke="#F56C6C" stroke-width="1.5"/><path d="M8 12h8M12 8v8" stroke="#F56C6C" stroke-width="1.5" stroke-linecap="round"/></svg>`,
          users: `<svg width="36" height="36" viewBox="0 0 24 24" fill="none" xmlns="http://www.w3.org/2000/svg"><path d="M16 11c1.657 0 3-1.567 3-3.5S17.657 4 16 4s-3 1.567-3 3.5S14.343 11 16 11zM8 11c1.657 0 3-1.567 3-3.5S9.657 4 8 4 5 5.567 5 7.5 6.343 11 8 11z" stroke="#409EFF" stroke-width="1.2" stroke-linecap="round" stroke-linejoin="round"/><path d="M2 20c0-3.314 2.686-6 6-6h8c3.314 0 6 2.686 6 6" stroke="#409EFF" stroke-width="1.2" stroke-linecap="round" stroke-linejoin="round"/></svg>`,
          warn: `<svg width="36" height="36" viewBox="0 0 24 24" fill="none" xmlns="http://www.w3.org/2000/svg"><path d="M12 2l9 16H3L12 2z" stroke="#E6A23C" stroke-width="1.5" stroke-linejoin="round"/><path d="M12 9v4" stroke="#E6A23C" stroke-width="1.5" stroke-linecap="round"/><circle cx="12" cy="17" r="0.5" fill="#E6A23C"/></svg>`
        }

        this.cards = [
          { title: '今日订单数', value: todayOrderCount, icon: icons.orders },
          { title: '今日销售额', value: this.fmtMoney(todaySales), icon: icons.money },
          { title: '新增用户数', value: todayUserCount, icon: icons.users },
          { title: '库存预警商品', value: warnCount, icon: icons.warn }
        ]

        // prepare sparkline data for last 7 days (we only kept pages covering last 7 days)
        this._allOrders = orders || []
        this._recentOrders = this.build7DaySeries(this._allOrders, this.metricMode)
      } catch (e) {
        console.error('loadStats error', e)
        // if admin endpoint fails (403/401), try user history as fallback
        try {
          const hist = await this.$api.listOrderHistory({ page: 0, size: 500 })
          let orders = []
          if (hist && hist.content) orders = hist.content
          else if (Array.isArray(hist)) orders = hist
          this._allOrders = orders || []
          this._recentOrders = this.build7DaySeries(this._allOrders, this.metricMode)
        } catch (e2) {
          this.error = (e && e.message) ? e.message : String(e)
        }
      } finally {
        this.loading = false
      }
    },
    build7DaySeries(orders, mode = 'count') {
      const days = []
      const now = new Date()
      for (let i = 6; i >= 0; i--) {
        const d = new Date(now.getFullYear(), now.getMonth(), now.getDate() - i)
        days.push({ date: d, key: d.toISOString().slice(0,10), count: 0 })
      }
      (orders || []).forEach(o => {
        const created = o.createdAt || o.created_date || o.created
        if (!created) return
        const key = new Date(created).toISOString().slice(0,10)
        const day = days.find(d => d.key === key)
        if (!day) return
        if (mode === 'sales') {
          const amt = parseFloat(o.totalAmount || o.total || o.amount || 0) || 0
          day.count += amt
        } else {
          day.count++
        }
      })
      return days.map(d => Number(d.count))
    },
    onMetricChange() {
      // recompute series from cached allOrders
      this._recentOrders = this.build7DaySeries(this._allOrders, this.metricMode)
    },
    async loadAudit(page = 0) {
      this.auditLoading = true
      try {
        const res = await this.$api.getSyncAudit({ page, size: this.auditSize })
        let items = []
        if (res && res.content) {
          items = res.content
          this.auditTotal = res.totalElements || (res.total && Number(res.total)) || (items.length + page * this.auditSize)
        } else if (Array.isArray(res)) {
          items = res
          this.auditTotal = items.length
        }
        this.auditItems = (items || []).map(it => ({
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
        console.error('loadAudit error', e)
      } finally {
        this.auditLoading = false
      }
    },
    onAuditPageChange(page) {
      this.auditPage = page - 1
      this.loadAudit(this.auditPage)
    },
    formatTime(t) {
      if (!t) return '-'
      try {
        const d = new Date(t)
        if (isNaN(d)) return String(t)
        return d.toLocaleString()
      } catch (e) { return String(t) }
    },
    showTooltip(e, v, i) {
      try {
        const wrap = this.$refs.chartRef
        if (!wrap) return
        const rect = wrap.getBoundingClientRect()
        const x = e.clientX - rect.left
        const y = e.clientY - rect.top
        const text = this.metricMode === 'sales' ? ('¥' + Number(v).toFixed(2)) : (v + ' 单')
        this.tooltip.show = true
        this.tooltip.text = text
        this.tooltip.style = { left: (x) + 'px', top: (y) + 'px' }
      } catch (err) { /* ignore */ }
    },
    hideTooltip() {
      this.tooltip.show = false
    },
    getDayLabel(i) {
      const now = new Date()
      const d = new Date(now.getFullYear(), now.getMonth(), now.getDate() - (6 - i))
      return `${d.getMonth()+1}/${d.getDate()}`
    }
  },
  computed: {
    chartMax() {
      if (!this._recentOrders || !this._recentOrders.length) return 1
      return Math.max(1, Math.max(...this._recentOrders))
    }
  }
}
</script>

<style scoped>
.chart-wrap { width: 100%; }
.chart-tooltip {
  position: absolute;
  background: rgba(0,0,0,0.75);
  color: #fff;
  padding: 6px 8px;
  border-radius: 4px;
  font-size: 12px;
  pointer-events: none;
  transform: translate(-50%, -120%);
  white-space: nowrap;
  z-index: 10;
}
</style>
