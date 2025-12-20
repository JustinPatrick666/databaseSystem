<template>
  <div>
    <div style="display:flex;justify-content:space-between;margin-bottom:12px">
      <div style="font-weight:600">订单管理</div>
      <el-select v-model="filterStatus" placeholder="按状态筛选" style="width:180px">
        <el-option label="全部" value=""></el-option>
        <el-option label="待发货" value="pending"></el-option>
        <el-option label="已发货" value="shipped"></el-option>
        <el-option label="已取消" value="cancelled"></el-option>
      </el-select>
    </div>

    <el-table :data="filteredOrders" style="width:100%" row-key="orderId">
      <el-table-column prop="orderId" label="订单ID" width="180"/>
      <el-table-column prop="user" label="用户" width="160"/>
      <el-table-column prop="totalAmount" label="总额" width="140">
        <template #default="{ row }">¥{{ Number(row.totalAmount).toFixed(2) }}</template>
      </el-table-column>
      <el-table-column prop="status" label="状态" width="120"/>
      <el-table-column prop="createdAt" label="下单时间" width="200">
        <template #default="{ row }">{{ fmtDate(row.createdAt) }}</template>
      </el-table-column>
      <el-table-column type="expand">
        <template #default="{ row }">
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
        </template>
      </el-table-column>
      <el-table-column label="操作" width="260">
        <template #default="{ row }">
          <el-button size="mini" @click="changeStatus(row,'shipped')">标记已发货</el-button>
          <el-button size="mini" type="warning" @click="changeStatus(row,'cancelled')">取消订单</el-button>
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
      filterStatus: '',
      orders: [],
      // simple in-memory cache for userId -> username
      userCache: {},
      pageSize: 20,
      currentPage: 1,
      totalElements: 0
    }
  },
  computed: {
    filteredOrders() {
      if (!this.filterStatus) return this.orders
      return this.orders.filter(o => o.status === this.filterStatus)
    }
  },
  async created() { await this.loadOrders(0) },
  methods: {
    fmtDate(d) { if (!d) return ''; try { return new Date(d).toLocaleString() } catch (e) { return d } },
    async loadOrders(pageIndex) {
      try {
        const page = await this.$api.listAdminOrders({ page: pageIndex, size: this.pageSize, sort: 'createdAt,desc' })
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

        // normalize fields expected by UI
        this.orders = (items || []).map(o => ({
          orderId: o.orderId || o.id || o.order_id,
          user: (o.user && (o.user.username || o.user.name)) || o.userName || '',
          totalAmount: o.totalAmount || o.total || o.amount || 0,
          status: o.status,
          createdAt: o.createdAt,
          items: o.items || [],
          payment: o.payment || null
        }))

        // fill missing usernames by resolving order -> user -> username
        await Promise.all(this.orders.map(async ord => {
          if (!ord.user && ord.orderId) {
            try {
              const od = await this.$api.getOrder(ord.orderId)
              const userId = od && ((od.user && (od.user.userId || od.user.id)) || od.userId || od.user?.id)
              if (userId) {
                if (this.userCache[userId]) {
                  ord.user = this.userCache[userId]
                } else {
                  try {
                    const u = await this.$api.getUser(userId)
                    const uname = u ? (u.username || u.name || '') : ''
                    this.userCache[userId] = uname
                    ord.user = uname
                  } catch (ue) {
                    // ignore
                  }
                }
              }
            } catch (e) {
              // ignore
            }
          }
        }))
      } catch (e) {
        this.$message.error('获取订单失败，使用示例数据回退')
        this.orders = [ { orderId: 'ORD1001', user: 'alice', totalAmount: 199, status: 'pending' } ]
        this.totalElements = this.orders.length
      }
    },
    onPageChange(p) { this.loadOrders(p - 1) },
    async changeStatus(row, status) {
      try {
        await this.$api.updateOrder(row.orderId || row.order_id || row.id, { status })
        this.$message.success('已更新')
        await this.loadOrders(this.currentPage - 1)
      } catch (e) {
        row.status = status
        this.$message.error('更新失败，已本地修改')
      }
    }
  }
}
</script>

<style scoped>
</style>
