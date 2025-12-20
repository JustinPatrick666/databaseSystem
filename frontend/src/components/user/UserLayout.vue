<template>
  <el-container style="height:100vh">
    <el-header style="background:#fff;padding:8px 16px;display:flex;justify-content:space-between;align-items:center">
      <div style="font-weight:600">电商平台 - 用户端</div>
      <div>
        <el-button type="text" @click="goProfile">个人中心</el-button>
        <el-button type="text" @click="logout">退出</el-button>
      </div>
    </el-header>
    <el-container>
      <el-aside width="220px">
        <el-menu router default-active="/app/home">
          <el-menu-item index="/app/home">🏠 首页</el-menu-item>
          <!-- 购物车已移除：下单在商品详情页完成 -->
          <el-menu-item index="/app/orders">🧾 我的订单</el-menu-item>
          <el-menu-item index="/app/profile">👤 个人中心</el-menu-item>
          <el-menu-item index="/app/security">🔒 账户安全</el-menu-item>
          <el-menu-item index="/app/support">💬 客服帮助</el-menu-item>
        </el-menu>
      </el-aside>
      <el-main style="padding:16px;overflow:auto">
        <router-view />
      </el-main>
    </el-container>
  </el-container>
</template>

<script>
export default {
  methods: {
    logout() {
      localStorage.removeItem('userRole')
      localStorage.removeItem('userId')
      this.$router.push('/')
    },
    goProfile() { this.$router.push('/app/profile') }
  }
}
</script>

<style scoped>
</style>
