<template>
  <el-container style="height:100vh">
    <el-aside width="220px">
      <AdminSidebar />
    </el-aside>
    <el-container>
      <el-header style="background:#fff;padding:12px 16px">
        <div style="display:flex;justify-content:space-between;align-items:center">
          <div style="font-weight:600">管理员后台</div>
          <div>
            <el-button type="text" @click="logout">退出</el-button>
          </div>
        </div>
      </el-header>
      <el-main style="padding:16px;overflow:auto">
        <router-view />
      </el-main>
    </el-container>
  </el-container>
</template>

<script>
import AdminSidebar from './AdminSidebar.vue'
export default {
  components: { AdminSidebar },
  methods: {
    logout() {
      localStorage.removeItem('userRole')
      this.$router.push('/')
    }
  }
}
</script>

<style scoped>
</style>
