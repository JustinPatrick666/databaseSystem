<template>
  <div>
    <div style="font-weight:600;margin-bottom:12px">高级查询（只读 SELECT，最多返回 1000 行）</div>
    <el-input type="textarea" v-model="sql" :rows="6" placeholder="输入 SELECT 语句"></el-input>
    <div style="margin-top:8px">
      <el-button type="primary" @click="run">执行</el-button>
    </div>

    <div v-if="columns.length" style="margin-top:12px">
      <el-table :data="rows.slice(0,1000)" style="width:100%">
        <el-table-column v-for="col in columns" :key="col" :prop="col" :label="col" />
      </el-table>
    </div>
  </div>
</template>

<script>
export default {
  data() {
    return { sql: '', columns: [], rows: [] }
  },
  methods: {
    run() {
      const s = (this.sql || '').trim()
      if (!/^select\s+/i.test(s)) { this.$message.error('仅允许执行 SELECT 语句'); return }
      if (/;/.test(s) && s.trim().slice(-1) !== ';') {
        // do nothing special
      }
      // 注意：此处为前端示例，真实环境应调用后端接口执行 SQL（后端应限制只读且做安全检查）
      // 这里返回示例数据
      this.columns = ['id', 'sample_col']
      this.rows = Array.from({ length: 3 }).map((_, i) => ({ id: i + 1, sample_col: '示例' + (i + 1) }))
    }
  }
}
</script>

<style scoped>
</style>
