<template>
  <div>
    <div style="font-weight:600;margin-bottom:12px">支付记录</div>
    <el-table :data="payments" style="width:100%">
      <el-table-column prop="id" label="支付记录ID" />
      <el-table-column prop="orderId" label="订单ID" width="260"/>
      <el-table-column prop="payer" label="支付人" width="160"/>
      <el-table-column prop="amount" label="金额" width="120"/>
      <el-table-column prop="status" label="状态" width="120"/>
      <el-table-column label="操作" width="160">
        <template #default="{ row }">
          <el-button size="mini" type="warning" @click="markAnomaly(row)">标记异常</el-button>
        </template>
      </el-table-column>
    </el-table>
    <div style="display:flex;justify-content:center;margin-top:12px">
      <el-pagination background :page-size="pageSize" :current-page.sync="currentPage" :total="totalElements" layout="prev, pager, next, jumper" @current-change="onPageChange" />
    </div>
  </div>
</template>

<script>
export default {
  data() {
    return {
      payments: [],
      pageSize: 20,
      currentPage: 1,
      totalElements: 0,
      userCache: {}
    }
  },
  async created() { await this.loadPayments(0) },
  methods: {
    async loadPayments(pageIndex) {
      try {
        const page = await this.$api.listPayments({ page: pageIndex, size: this.pageSize, sort: 'createdAt,desc' })
        let items = []
        if (page && page.content) {
          items = page.content
          this.totalElements = page.totalElements || 0
          this.currentPage = (page.number || 0) + 1
        } else if (Array.isArray(page)) {
          items = page
          this.totalElements = items.length
          this.currentPage = 1
        }

        // normalize display fields and keep raw references for lookups
        this.payments = (items || []).map(p => ({
          id: p.id || p.paymentId,
          orderId: p.orderId || (p.order && (p.order.orderId || p.order.id)) || '',
          amount: p.amount,
          status: p.status,
          payer: p.payerUsername || (p.username && (p.user.username || p.user.name)) || '',
          _rawUserId: (p.user && (p.user.userId || p.user.id)) || p.userId || p.payerId || null
        }))

        // fill missing payer username by resolving order -> user -> username when necessary
        await Promise.all(this.payments.map(async it => {
          // if payer missing but orderId present, try to get userId from order
          try {
            if (!it.payer && it.orderId) {
              let userId = null
              try {
                const ord = await this.$api.getOrder(it.orderId)
                userId = ord && ((ord.user && (ord.user.userId || ord.user.id)) || ord.userId || ord.user?.id)
              } catch (oe) {
                userId = null
              }
              if (userId) {
                if (this.userCache[userId]) {
                  it.payer = this.userCache[userId]
                } else {
                  try {
                    const u = await this.$api.getUser(userId)
                    const uname = u ? (u.username || u.name || '') : ''
                    this.userCache[userId] = uname
                    it.payer = uname
                  } catch (ue) {
                    // ignore
                  }
                }
              }
            }
            // fallback: if payer still missing but _rawUserId exists, fetch directly
            if (!it.payer && it._rawUserId) {
              const uid = it._rawUserId
              if (this.userCache[uid]) it.payer = this.userCache[uid]
              else {
                try {
                  const u = await this.$api.getUser(uid)
                  const uname = u ? (u.username || u.name || '') : ''
                  this.userCache[uid] = uname
                  it.payer = uname
                } catch (e) { }
              }
            }
          } catch (e) {
            // ignore per-item errors
          }
        }))
      } catch (e) {
        this.$message.error('获取支付记录失败，使用示例数据回退')
        this.payments = [ { id: 'PAY1001', orderId: 'ORD1001', payer: '示例用户', amount: '¥199', status: 'OK' } ]
        this.totalElements = this.payments.length
      }
    },
    onPageChange(p) { this.loadPayments(p - 1) },
    async markAnomaly(row) {
      try {
        await this.$api.updatePayment(row.id, { status: 'ANOMALY' })
        this.$message.warning('已标记为异常')
        await this.loadPayments(this.currentPage - 1)
      } catch (e) {
        row.status = 'ANOMALY'
        this.$message.warning('已本地标记为异常（后端更新失败）')
      }
    }
  }
}
</script>

<style scoped>
</style>
