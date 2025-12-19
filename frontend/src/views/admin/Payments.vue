<template>
  <div>
    <div style="font-weight:600;margin-bottom:12px">支付记录</div>
    <el-table :data="payments" style="width:100%">
      <el-table-column prop="id" label="支付ID" width="180"/>
      <el-table-column prop="orderId" label="订单ID" width="160"/>
      <el-table-column prop="amount" label="金额" width="120"/>
      <el-table-column prop="status" label="状态" width="120"/>
      <el-table-column label="操作" width="160">
        <template #default="{ row }">
          <el-button size="mini" type="warning" @click="markAnomaly(row)">标记异常</el-button>
        </template>
      </el-table-column>
    </el-table>
  </div>
</template>

<script>
export default {
  data() {
    return {
      payments: []
    }
  },
  async created() { await this.loadPayments() },
  methods: {
    async loadPayments() {
      try {
        const list = await this.$api.listPayments()
        // normalize display fields
        this.payments = (list || []).map(p => ({ id: p.id || p.paymentId, orderId: p.order?.orderId || p.orderId, amount: p.amount, status: p.status }))
      } catch (e) {
        this.$message.error('获取支付记录失败，使用示例数据回退')
        this.payments = [ { id: 'PAY1001', orderId: 'ORD1001', amount: '¥199', status: 'OK' } ]
      }
    },
    async markAnomaly(row) {
      try {
        await this.$api.updatePayment(row.id, { status: 'ANOMALY' })
        this.$message.warning('已标记为异常')
        await this.loadPayments()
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
