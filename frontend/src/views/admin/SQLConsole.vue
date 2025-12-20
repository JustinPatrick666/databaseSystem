<template>
  <div>
    <div style="font-weight:600;margin-bottom:12px">高级查询（只读 SELECT，管理员专用）</div>

    <el-row :gutter="12">
      <el-col :span="16">
        <el-input type="textarea" v-model="sql" :rows="6" placeholder="输入 SELECT 语句"></el-input>
      </el-col>
      <el-col :span="8">
        <div style="display:flex;flex-direction:column">
          <el-form label-position="top">
            <el-form-item label="数据源">
              <el-select v-model="source" placeholder="选择数据源">
                <el-option label="MySQL" value="mysql"></el-option>
                <el-option label="Oracle" value="oracle"></el-option>
                <el-option label="SQL Server" value="sqlserver"></el-option>
              </el-select>
            </el-form-item>
            <el-form-item label="最大返回行数">
              <el-input-number v-model="maxRows" :min="1" :max="5000" :step="100" />
            </el-form-item>
            <el-form-item>
              <el-button type="primary" :loading="loading" @click="run">执行</el-button>
              <el-button @click="clear" style="margin-left:8px">清空</el-button>
            </el-form-item>
          </el-form>
        </div>
      </el-col>
    </el-row>

    <div v-if="error" style="margin-top:8px;color:#f56c6c">{{ error }}</div>

    <div v-if="columns.length" style="margin-top:12px">
      <el-table :data="rows" style="width:100%" :max-height="400">
        <el-table-column v-for="col in columns" :key="col" :prop="col" :label="col">
          <template #default="{ row }">
            <span>{{ normalize(row[col]) }}</span>
          </template>
        </el-table-column>
      </el-table>
    </div>
  </div>
</template>

<script>
export default {
  data() {
    return {
      sql: '',
      source: 'mysql',
      maxRows: 500,
      columns: [],
      rows: [],
      loading: false,
      error: ''
    }
  },
  methods: {
    normalize(val) {
      if (val === null || val === undefined) return ''
      if (typeof val === 'object') {
        // Oracle LOB/binary representation -> try to display bytes or length
        if (val.bytes) return String(val.bytes)
        if (val.length !== undefined) return `[BLOB length=${val.length}]`
        try { return JSON.stringify(val) } catch (e) { return String(val) }
      }
      return String(val)
    },
    clear() {
      this.sql = ''
      this.columns = []
      this.rows = []
      this.error = ''
    },
    async run() {
      this.error = ''
      const s = (this.sql || '').trim()
      if (!s) { this.error = 'SQL 不能为空'; return }
      if (!/^select\s+/i.test(s)) { this.error = '仅允许执行 SELECT 语句'; return }
      this.loading = true
      try {
        const body = { source: this.source, sql: s }
        const res = await this.$api.executeSQL(body, this.maxRows)
        if (res && res.columns && Array.isArray(res.columns)) {
          this.columns = res.columns
          this.rows = Array.isArray(res.rows) ? res.rows : []
        } else {
          this.columns = []
          this.rows = []
          this.error = '后端未返回 columns/rows 格式'
        }
      } catch (err) {
        console.error('sql execute error', err)
        let msg = '执行失败'
        if (err && err.body) {
          if (typeof err.body === 'string') msg = err.body
          else if (err.body.message) msg = err.body.message
          else msg = JSON.stringify(err.body)
        } else if (err && err.message) msg = err.message
        this.error = msg
      } finally {
        this.loading = false
      }
    }
  }
}
</script>

<style scoped>
</style>
