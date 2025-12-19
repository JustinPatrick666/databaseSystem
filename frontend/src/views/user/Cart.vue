<template>
  <div>
    <div style="font-weight:600;margin-bottom:12px">我的购物车</div>
    <el-table :data="cart" style="width:100%">
      <el-table-column prop="id" label="商品ID" width="100"/>
      <el-table-column prop="name" label="名称"/>
      <el-table-column label="单价" width="120">
        <template #default="{ row }">¥{{ row.price }}</template>
      </el-table-column>
      <el-table-column label="数量" width="160">
        <template #default="{ row }">
          <el-input-number v-model="row.qty" :min="1" @change="save" />
        </template>
      </el-table-column>
      <el-table-column label="小计" width="120">
        <template #default="{ row }">¥{{ (row.price * row.qty).toFixed(2) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="160">
        <template #default="{ row }">
          <el-button size="mini" type="danger" @click="remove(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <div style="display:flex;justify-content:space-between;align-items:center;margin-top:12px">
      <div>合计：<span style="color:#f56c6c;font-weight:600">¥{{ total }}</span></div>
      <div>
        <el-button type="primary" :disabled="!cart.length" @click="checkout">去结算</el-button>
      </div>
    </div>
  </div>
</template>

<script>
export default {
  data() { return { cart: [] } },
  computed: {
    total() { return this.cart.reduce((s, i) => s + i.price * i.qty, 0).toFixed(2) }
  },
  created() { this.load() },
  methods: {
    load() {
      const userId = localStorage.getItem('userId') || 'guest'
      this.cart = JSON.parse(localStorage.getItem(`cart_${userId}`) || '[]')
    },
    save() {
      const userId = localStorage.getItem('userId') || 'guest'
      localStorage.setItem(`cart_${userId}`, JSON.stringify(this.cart))
    },
    remove(row) { this.cart = this.cart.filter(i => i.id !== row.id); this.save() },
    async checkout() {
      const userId = localStorage.getItem('userId')
      const token = this.$api.getToken && this.$api.getToken()
      if (!token || !userId || userId === 'guest') {
        // fallback to localStorage behavior
        const orders = JSON.parse(localStorage.getItem('orders') || '[]')
        const order = { id: 'UORD' + Date.now(), userId: userId || 'guest', items: this.cart, total: this.total, status: 'pending' }
        orders.push(order)
        localStorage.setItem('orders', JSON.stringify(orders))
        localStorage.removeItem(`cart_${userId || 'guest'}`)
        this.cart = []
        this.$message.success('下单成功（本地示例）')
        this.$router.push('/app/orders')
        return
      }
      try {
        // 调用推荐的 checkout 接口，后端会校验库存、扣减并返回创建的订单实体
        const items = this.cart.map(i => ({ productId: i.id, quantity: i.qty }))
        const body = { items, paymentMethod: 'credit_card' }
        // 不传 userId，后端会从 token 中解析
        const created = await this.$api.checkout(body)
        if (!created) throw new Error('Empty response from server')
        // 成功：清空购物车并跳转到我的订单
        localStorage.removeItem(`cart_${userId}`)
        this.cart = []
        this.$message.success('下单成功')
        this.$router.push('/app/orders')
      } catch (e) {
        // 根据后端返回的错误信息展示不同提示
        const msg = (e && e.message) ? e.message : '下单失败'
        if (msg.includes('Unauthorized') || msg.includes('401')) {
          this.$message.error('未授权，请先登录')
          this.$router.push('/')
          return
        }
        this.$message.error('下单失败：' + msg)
        console.error('checkout error', e)
      }
    }
  }
}
</script>

<style scoped>
</style>
