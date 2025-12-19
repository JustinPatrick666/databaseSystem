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

    <el-table :data="filteredOrders" style="width:100%">
      <el-table-column prop="id" label="订单ID" width="140"/>
      <el-table-column prop="user" label="用户"/>
      <el-table-column prop="total" label="总额" width="120"/>
      <el-table-column prop="status" label="状态" width="120"/>
      <el-table-column label="操作" width="260">
        <template #default="{ row }">
          <el-button size="mini" @click="changeStatus(row,'shipped')">标记已发货</el-button>
          <el-button size="mini" type="warning" @click="changeStatus(row,'cancelled')">取消订单</el-button>
        </template>
      </el-table-column>
    </el-table>
  </div>
</template>

<script>
export default {
  data() {
    return {
      filterStatus: '',
      orders: []
    }
  },
  computed: {
    filteredOrders() {
      if (!this.filterStatus) return this.orders
      return this.orders.filter(o => o.status === this.filterStatus)
    }
  },
  async created() { await this.loadOrders() },
  methods: {
    async loadOrders() {
      try {
        const list = await this.$api.listOrders()
        this.orders = list || []
      } catch (e) {
        this.$message.error('获取订单失败，使用示例数据回退')
        this.orders = [ { id: 'ORD1001', user: 'alice', total: '¥199', status: 'pending' } ]
      }
    },
    async changeStatus(row, status) {
      try {
        await this.$api.updateOrder(row.id || row.orderId, { status })
        this.$message.success('已更新')
        await this.loadOrders()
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
