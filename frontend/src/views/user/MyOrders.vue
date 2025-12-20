<template>
  <div>
    <div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:12px">
      <div style="font-weight:600">我的订单</div>
    </div>

    <el-table :data="orders" style="width:100%" row-key="orderId" :default-expand-all="false">
      <el-table-column prop="orderId" label="订单ID" />
      <el-table-column prop="productNames" label="商品名称" />
      <el-table-column prop="totalAmount" label="总额" width="140">
        <template #default="{ row }">¥{{ Number(row.totalAmount).toFixed(2) }}</template>
      </el-table-column>
      <el-table-column prop="status" label="状态" width="120"/>
      <el-table-column prop="createdAt" label="下单时间" width="200">
        <template #default="{ row }">{{ fmtDate(row.createdAt) }}</template>
      </el-table-column>
      <el-table-column type="expand">
        <template #default="{ row }">
          <div style="background:#f5f7fa;padding:12px;border-radius:6px">
            <div style="margin-bottom:8px;font-weight:600">商品清单</div>
            <el-table :data="row.items || []" style="width:100%" size="small">
            <el-table-column prop="productId" label="商品ID" width="140"/>
            <el-table-column prop="quantity" label="数量" width="80"/>
            <el-table-column prop="unitPrice" label="单价" width="120">
              <template #default="{ row: it }">¥{{ Number(it.unitPrice).toFixed(2) }}</template>
            </el-table-column>
            <el-table-column label="小计" width="120">
              <template #default="{ row: it }">¥{{ (Number(it.unitPrice || 0) * Number(it.quantity || 0)).toFixed(2) }}</template>
            </el-table-column>
          </el-table>
            <div style="margin-top:8px">
              <div style="font-weight:600;margin-top:8px">支付信息</div>
              <div v-if="row.payment">支付方式：{{ row.payment.paymentMethod }}，金额：¥{{ Number(row.payment.amount).toFixed(2) }}，状态：{{ row.payment.status }}，时间：{{ fmtDate(row.payment.paidAt) }}</div>
              <div v-else>暂无支付信息</div>
            </div>
          </div>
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
  data() { return { orders: [], pageSize: 10, currentPage: 1, totalElements: 0 } },
  async created() { await this.loadPage(0) },
  methods: {
    fmtDate(d) { if (!d) return ''; try { return new Date(d).toLocaleString() } catch (e) { return d } },
    async loadPage(pageIndex) {
      try {
        const page = await this.$api.listOrderHistory({ page: pageIndex, size: this.pageSize, sort: 'createdAt,desc' })
        if (page && page.content) {
          this.orders = page.content || []
          // fill product names for each order by looking up productId -> productName
          this._productCache = this._productCache || {}
          await Promise.all(this.orders.map(async order => {
            try {
              const items = order.items || []
              const names = await Promise.all(items.map(async it => {
                const pid = it.productId || it.productId || it.product || it.product_id
                if (!pid) return ''
                if (this._productCache[pid]) return this._productCache[pid]
                try {
                  const p = await this.$api.getProduct(pid)
                  const name = p ? (p.productName || p.name || '') : ''
                  this._productCache[pid] = name
                  return name
                } catch (e) { return '' }
              }))
              order.productNames = names.filter(Boolean).join(', ')
            } catch (e) { order.productNames = '' }
          }))
          this.totalElements = page.totalElements || 0
          this.currentPage = (page.number || 0) + 1
        } else {
          this.orders = page || []
          this.totalElements = Array.isArray(this.orders) ? this.orders.length : 0
        }
      } catch (e) {
        // fallback to local orders saved in localStorage
        const local = JSON.parse(localStorage.getItem('orders') || '[]')
        this.orders = local
        this.totalElements = this.orders.length
        this.currentPage = 1
      }
    },
    onPageChange(p) { this.loadPage(p - 1) }
  }
}
</script>

<style scoped>
</style>
