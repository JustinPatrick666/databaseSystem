<template>
  <div>
    <el-card v-if="product">
      <div style="display:flex;gap:16px">
        <div style="width:240px;height:240px;background:#f5f7fa;display:flex;align-items:center;justify-content:center">图片</div>
        <div style="flex:1">
          <div style="font-size:20px;font-weight:700">{{ product.productName || product.name }}</div>
          <div style="color:#909399;margin:8px 0">分类：{{ product.category }}</div>
          <div style="margin-bottom:8px">{{ product.description }}</div>
          <div style="margin-bottom:8px">库存：<span v-if="inventory && inventory.stockQuantity!==undefined">{{ inventory.stockQuantity }}</span><span v-else>暂无库存</span></div>
          <div style="font-weight:700;color:#f56c6c;font-size:18px">¥{{ product.price }}</div>
          <div style="margin-top:12px;display:flex;gap:8px;align-items:center">
            <el-input-number v-model="quantity" :min="1" :max="inventory && inventory.stockQuantity ? inventory.stockQuantity : 9999" />
            <el-select v-model="paymentMethod" placeholder="支付方式" style="width:160px">
              <el-option label="信用卡" value="credit_card"></el-option>
              <el-option label="支付宝" value="alipay"></el-option>
              <el-option label="微信" value="wechat"></el-option>
            </el-select>
            <el-button type="primary" :loading="loading" @click="checkout">下单</el-button>
          </div>
        </div>
      </div>
    </el-card>
    <div v-else>加载中或未找到商品</div>
  </div>
</template>

<script>
export default {
  data() {
    return { product: null, inventory: null, quantity: 1, paymentMethod: 'credit_card', loading: false }
  },
  async created() {
    const id = this.$route.params.id
    try {
      const detail = await this.$api.getProduct(id)
      this.product = detail || null
      try {
        const inv = await this.$api.getInventory(id)
        this.inventory = inv || null
      } catch (e) { this.inventory = null }
    } catch (e) {
      this.product = null
    }
  },
  methods: {
    async checkout() {
      if (!this.product) return
      const productId = this.product.productId || this.product.id
      const qty = Number(this.quantity || 1)
      const token = this.$api.getToken && this.$api.getToken()
      if (!token) {
        this.$message.error('未登录，无法下单')
        this.$router.push('/')
        return
      }
      this.loading = true
      try {
        const body = { items: [{ productId: productId, quantity: qty }], paymentMethod: this.paymentMethod }
        const created = await this.$api.checkout(body)
        if (!created) throw new Error('Empty response from server')
        this.$message.success('下单成功')
        this.$router.push('/app/orders')
      } catch (e) {
        const msg = (e && e.message) ? e.message : '下单失败'
        if (msg.includes('Unauthorized') || msg.includes('401')) {
          this.$message.error('未授权，请先登录')
          this.$router.push('/')
        } else {
          this.$message.error('下单失败：' + msg)
        }
        console.error('checkout error', e)
      } finally {
        this.loading = false
      }
    }
  }
}
</script>

<style scoped>
</style>
