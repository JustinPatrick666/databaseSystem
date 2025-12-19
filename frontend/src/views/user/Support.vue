<template>
  <div>
    <div style="font-weight:600;margin-bottom:12px">客服帮助 / 提交工单</div>
    <el-form :model="form">
      <el-form-item label="主题"><el-input v-model="form.title" /></el-form-item>
      <el-form-item label="内容"><el-input type="textarea" v-model="form.content" /></el-form-item>
      <el-form-item>
        <el-button type="primary" @click="submit">提交</el-button>
      </el-form-item>
    </el-form>
  </div>
</template>

<script>
export default {
  data() { return { form: { title: '', content: '' } } },
  methods: {
    submit() {
      const tickets = JSON.parse(localStorage.getItem('tickets') || '[]')
      tickets.push({ id: 'T' + Date.now(), ...this.form, userId: localStorage.getItem('userId') || 'guest', status: 'open' })
      localStorage.setItem('tickets', JSON.stringify(tickets))
      this.$message.success('工单提交成功（示例）')
      this.form.title = this.form.content = ''
    }
  }
}
</script>

<style scoped>
</style>
