<template>
  <div>
    <div style="font-weight:600;margin-bottom:12px">账户安全</div>
    <el-form :model="form" ref="formRef" label-width="120px">
      <el-form-item label="新密码">
        <el-input type="password" v-model="form.password" autocomplete="new-password" />
      </el-form-item>
      <el-form-item label="确认密码">
        <el-input type="password" v-model="form.confirm" autocomplete="new-password" />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" :loading="saving" @click="change">修改密码</el-button>
      </el-form-item>
    </el-form>
  </div>
</template>

<script>
export default {
  data() { return { form: { password: '', confirm: '' }, saving: false } },
  methods: {
    async change() {
      if (!this.form.password || this.form.password.length < 6) { this.$message.error('密码长度至少6位'); return }
      if (this.form.password !== this.form.confirm) { this.$message.error('确认密码不一致'); return }
      this.saving = true
      try {
        await this.$api.updateCurrentUser({ password: this.form.password })
        this.$message.success('密码已更新')
        this.form.password = ''
        this.form.confirm = ''
      } catch (err) {
        console.error(err)
        const msg = err && err.message ? err.message : '修改失败'
        this.$message.error(msg)
      } finally {
        this.saving = false
      }
    }
  }
}
</script>

<style scoped>
</style>
