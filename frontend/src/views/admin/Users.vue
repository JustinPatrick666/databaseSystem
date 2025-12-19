<template>
  <div>
    <div style="display:flex;justify-content:space-between;margin-bottom:12px">
      <div style="font-weight:600">用户管理</div>
      <el-button type="primary" @click="openCreate">新增用户</el-button>
    </div>

    <el-table :data="users" style="width:100%">
      <el-table-column prop="id" label="ID" width="80" />
      <el-table-column prop="username" label="用户名" />
      <el-table-column prop="email" label="邮箱" />
      <el-table-column prop="status" label="状态" width="120">
        <template #default="{ row }">
          <el-tag type="success" v-if="row.status==='active'">启用</el-tag>
          <el-tag type="warning" v-else>禁用</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="240">
        <template #default="{ row }">
          <el-button size="mini" @click="edit(row)">编辑</el-button>
          <el-button size="mini" type="danger" @click="toggleStatus(row)">{{ row.status==='active' ? '禁用' : '启用' }}</el-button>
          <el-button size="mini" @click="remove(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog title="用户" :visible.sync="dialogVisible">
      <el-form :model="form">
        <el-form-item label="用户名"><el-input v-model="form.name" /></el-form-item>
        <el-form-item label="邮箱"><el-input v-model="form.email" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible=false">取消</el-button>
        <el-button type="primary" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script>
export default {
  data() {
    return {
      users: [],
      dialogVisible: false,
      form: { id: null, username: '', email: '', phone: '', roles: 'ROLE_USER' }
    }
  },
  async created() { await this.loadUsers() },
  methods: {
    async loadUsers() {
      try {
        const list = await this.$api.listUsers()
        this.users = list || []
      } catch (e) {
        this.$message.error('获取用户列表失败，使用本地数据回退')
        this.users = [ { id: 1, username: 'alice', email: 'alice@example.com', status: 'active' } ]
      }
    },
    openCreate() {
      this.form = { id: null, username: '', email: '', phone: '', roles: 'ROLE_USER' }
      this.dialogVisible = true
    },
    edit(row) {
      this.form = Object.assign({}, row)
      this.dialogVisible = true
    },
    save() {
      // 使用后端 API 创建或更新用户
      if (this.form.id) {
        this.$api.updateUser(this.form.id, this.form).then(updated => {
          this.$message.success('已更新')
          this.loadUsers()
        }).catch(err => this.$message.error('更新失败'))
      } else {
        this.$api.createUser(Object.assign({}, this.form)).then(created => {
          this.$message.success('已创建')
          this.loadUsers()
        }).catch(err => this.$message.error('创建失败'))
      }
      this.dialogVisible = false
    },
    toggleStatus(row) {
      // 这里假设后端通过 PUT 更新用户字段实现启用/禁用
      const newStatus = (row.status === 'active') ? 'disabled' : 'active'
      this.$api.updateUser(row.id, Object.assign({}, row, { status: newStatus })).then(() => {
        this.$message.success('已更新状态')
        this.loadUsers()
      }).catch(() => this.$message.error('操作失败'))
    },
    remove(row) {
      this.$api.deleteUser(row.id).then(() => { this.$message.success('已删除'); this.loadUsers() }).catch(() => this.$message.error('删除失败'))
    }
  }
}
</script>

<style scoped>
</style>
