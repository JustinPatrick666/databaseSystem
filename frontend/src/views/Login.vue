<template>
  <div style="display:flex;align-items:center;justify-content:center;height:100%">
    <el-card style="width:420px">
      <div style="font-size:18px;font-weight:600;margin-bottom:12px">登录（示例）</div>
      <el-form>
        <el-form-item label="用户名"><el-input v-model="username" /></el-form-item>
        <el-form-item label="密码"><el-input type="password" v-model="password" /></el-form-item>
        <div style="display:flex;justify-content:space-between;align-items:center;margin-top:12px">
            <el-button type="primary" @click="login">登录</el-button>
            <el-button type="success" @click="$router.push('/register')">注册</el-button>
          </div>
      </el-form>

      
    </el-card>
  </div>
</template>

<script>
export default {
  data() { return { username: '', password: '' } },
  methods: {
    async login() {
      if (!this.username || !this.password) { this.$message.error('请输入用户名和密码'); return }
      try {
        const data = await this.$api.login({ username: this.username, password: this.password })
        // 后端返回 { token, username, roles }
        const roles = data.roles || []
        const isAdmin = roles.includes('ROLE_ADMIN')
        const isUser = roles.includes('ROLE_USER')
        localStorage.setItem('userRole', isAdmin ? 'admin' : (isUser ? 'user' : 'guest'))
        // token 与 username 已由 api.login 存储
        this.$message.success('登录成功')
        if (isAdmin) this.$router.push('/admin')
        else this.$router.push('/app/home')
      } catch (e) {
        this.$message.error('登录失败：' + (e.message || e))
      }
    }
  }
}
</script>

<style scoped>
</style>
