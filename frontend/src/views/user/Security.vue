<template>
  <div>
    <div style="font-weight:600;margin-bottom:12px">账户安全</div>
    <el-form :model="form" label-width="120px">
      <el-form-item label="旧密码"><el-input type="password" v-model="form.oldPwd" /></el-form-item>
      <el-form-item label="新密码"><el-input type="password" v-model="form.newPwd" /></el-form-item>
      <el-form-item label="确认密码"><el-input type="password" v-model="form.confirmPwd" /></el-form-item>
      <el-form-item>
        <el-button type="primary" @click="change">修改密码</el-button>
      </el-form-item>
    </el-form>
  </div>
</template>

<script>
export default {
  data() { return { form: { oldPwd: '', newPwd: '', confirmPwd: '' } } },
  methods: {
    change() {
      if (!this.form.newPwd || this.form.newPwd !== this.form.confirmPwd) { this.$message.error('确认密码不一致'); return }
      // 示例：在真实应用中需要后端校验旧密码并更新
      this.$message.success('密码已修改（示例）')
      this.form.oldPwd = this.form.newPwd = this.form.confirmPwd = ''
    }
  }
}
</script>

<style scoped>
</style>
