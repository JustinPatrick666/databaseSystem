<template>
  <div>
    <div style="font-weight:600;margin-bottom:12px">个人中心</div>
    <el-form :model="profile" label-width="100px">
      <el-form-item label="用户名"><el-input v-model="profile.username" disabled /></el-form-item>
      <el-form-item label="邮箱"><el-input v-model="profile.email" disabled /></el-form-item>
      <el-form-item label="姓名"><el-input v-model="profile.name" /></el-form-item>
      <el-form-item label="手机号"><el-input v-model="profile.phone" /></el-form-item>
      <el-form-item label="收货地址"><el-input type="textarea" v-model="profile.address" /></el-form-item>
      <el-form-item>
        <el-button type="primary" @click="save">保存</el-button>
      </el-form-item>
    </el-form>
  </div>
</template>

<script>
export default {
  data() {
    return { profile: { username: '', email: '', name: '', phone: '', address: '' } }
  },
  async created() { await this.load() },
  methods: {
    async load() {
      try {
        const me = await this.$api.getCurrentUserRecord()
        if (me) { this.profile = Object.assign({}, me); return }
      } catch (e) {
        // fallback to localStorage
      }
      const userId = localStorage.getItem('userId') || 'guest'
      const users = JSON.parse(localStorage.getItem('users') || '[]')
      const me = users.find(u => String(u.id) === String(userId)) || { username: 'guest', email: '', name: '', phone: '', address: '' }
      this.profile = Object.assign({}, me)
    },
    async save() {
      try {
        const me = await this.$api.getCurrentUserRecord()
        if (me && me.id) {
          await this.$api.updateUser(me.id, this.profile)
          this.$message.success('已保存')
          return
        }
      } catch (e) {
        // fallback
      }
      const userId = localStorage.getItem('userId') || Date.now()
      let users = JSON.parse(localStorage.getItem('users') || '[]')
      const idx = users.findIndex(u => String(u.id) === String(userId))
      if (idx >= 0) users.splice(idx, 1, this.profile)
      else users.push(Object.assign({ id: userId, username: this.profile.username }, this.profile))
      localStorage.setItem('users', JSON.stringify(users))
      this.$message.success('已保存')
    }
  }
}
</script>

<style scoped>
</style>
