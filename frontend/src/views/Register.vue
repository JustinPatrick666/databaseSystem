<template>
  <div style="display:flex;align-items:center;justify-content:center;height:100%">
    <el-card style="width:520px">
      <div style="font-size:18px;font-weight:600;margin-bottom:12px">注册新用户</div>
      <el-form :model="reg">
        <el-form-item label="用户名"><el-input v-model="reg.username" /></el-form-item>
        <el-form-item label="邮箱"><el-input v-model="reg.email" /></el-form-item>
        <el-form-item label="手机号"><el-input v-model="reg.phone" /></el-form-item>
        <el-form-item label="密码"><el-input type="password" v-model="reg.password" /></el-form-item>
        <div style="display:flex;justify-content:flex-end;margin-top:12px">
          <el-button @click="$router.push('/')">返回登录</el-button>
          <el-button type="primary" @click="register">注册</el-button>
        </div>
      </el-form>
    </el-card>
  </div>
</template>

<script>
export default {
  data() {
    return {
      reg: { username: '', email: '', phone: '', password: '' }
    }
  },
  methods: {
    async register() {
      if (!this.reg.username || !this.reg.password) {
        this.$message.error('请填写用户名和密码')
        return
      }
      const body = { username: this.reg.username, email: this.reg.email, phone: this.reg.phone, password: this.reg.password }
      try {
        const data = await this.$api.register(body)
        // determine role: if backend returned a token treat as logged-in user by default
        let role = 'guest'
        if (data && data.token) {
          role = (data.roles && data.roles.includes && data.roles.includes('ROLE_ADMIN')) ? 'admin' : 'user'
        }
        localStorage.setItem('userRole', role)
        this.$message.success('注册成功')
        this.$router.push(role === 'admin' ? '/admin' : '/app/home')
        return
      } catch (e) {
        this.$message.error('后端注册失败：' + (e.message || e))
        // 继续执行本地回退（示例）
      }

      const users = JSON.parse(localStorage.getItem('users') || '[]')
      const id = Date.now()
      users.push({ id, username: this.reg.username, email: this.reg.email, phone: this.reg.phone })
      localStorage.setItem('users', JSON.stringify(users))
      localStorage.setItem('userRole', 'user')
      localStorage.setItem('userId', id)
      this.$message.info('后端注册失败或未响应，已在本地创建账号并登录（仅示例）')
      this.$router.push('/app/home')
    }
  }
}
</script>

<style scoped>
</style>
