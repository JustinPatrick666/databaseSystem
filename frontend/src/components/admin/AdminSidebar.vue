<template>
  <el-menu :default-active="active" router class="el-menu-vertical-demo" background-color="#ffffff" text-color="#303133" unique-opened>
    <el-menu-item index="/admin">
      <span class="menu-icon">📊</span>
      <span>仪表盘</span>
    </el-menu-item>
    <el-sub-menu index="/admin/users">
      <template #title><span class="menu-icon">👥</span><span>用户管理</span></template>
      <el-menu-item index="/admin/users">用户列表</el-menu-item>
    </el-sub-menu>
    <el-sub-menu index="/admin/products">
      <template #title><span class="menu-icon">🛍️</span><span>商品管理</span></template>
      <el-menu-item index="/admin/products">商品列表</el-menu-item>
    </el-sub-menu>
    <el-menu-item index="/admin/inventory">
      <span class="menu-icon">📦</span>
      <span>库存管理</span>
    </el-menu-item>
    <el-menu-item index="/admin/orders">
      <span class="menu-icon">🧾</span>
      <span>订单管理</span>
    </el-menu-item>
    <el-menu-item index="/admin/payments">
      <span class="menu-icon">💳</span>
      <span>支付记录</span>
    </el-menu-item>
    <el-menu-item index="/admin/sql">
      <span class="menu-icon">🔍</span>
      <span>高级查询</span>
    </el-menu-item>
    <el-menu-item index="/admin/anomalies">
      <span class="menu-icon">⚠️</span>
      <span>异常处理</span>
    </el-menu-item>
  </el-menu>
</template>

<script>
export default {
  computed: {
    active() {
      return this.$route.path
    }
  }
}
</script>

<style scoped>
.menu-icon { margin-right:8px }
</style>
