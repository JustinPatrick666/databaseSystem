<template>
  <div>
    <div style="font-weight:600;margin-bottom:12px">我的订单</div>
    <el-table :data="myOrders" style="width:100%">
      <el-table-column prop="id" label="订单ID" width="180"/>
      <el-table-column prop="total" label="总额" width="120"/>
      <el-table-column prop="status" label="状态" width="120"/>
      <el-table-column label="操作" width="240">
        <template #default="{ row }">
          <el-button size="mini" v-if="row.status==='pending'" @click="cancel(row)">取消订单</el-button>
          <el-button size="mini" v-if="row.status==='shipped'" @click="confirm(row)">确认收货</el-button>
        </template>
      </el-table-column>
    </el-table>
  </div>
</template>

<script>
export default {
  data() { return { orders: [] } },
  computed: {
    myOrders() {
      const userId = this.currentUserId || localStorage.getItem('userId') || 'guest'
      // backend order structure: order.user.userId
      return (this.orders || []).filter(o => (o.user && String(o.user.userId) === String(userId)) || o.userId === userId)
    }
  },
  async created() {
    await this.loadOrders()
  },
  methods: {
    async loadOrders() {
      try {
        const me = await this.$api.getCurrentUserRecord()
        this.currentUserId = me && me.id
        const list = await this.$api.listOrders()
        this.orders = list || []
      } catch (e) {
        // fallback to localStorage
        this.orders = JSON.parse(localStorage.getItem('orders') || '[]')
      }
    },
    async cancel(row) {
      try {
        await this.$api.updateOrder(row.id || row.orderId, { status: 'cancelled' })
        this.$message.success('已取消')
        await this.loadOrders()
      } catch (e) {
        row.status = 'cancelled'
        this.save()
      }
    },
    async confirm(row) {
      try {
        await this.$api.updateOrder(row.id || row.orderId, { status: 'completed' })
        this.$message.success('确认收货')
        await this.loadOrders()
      } catch (e) {
        row.status = 'completed'
        this.save()
      }
    },
    save() { localStorage.setItem('orders', JSON.stringify(this.orders)); this.$message.success('已更新') }
  }
}
</script>

<style scoped>
</style>
