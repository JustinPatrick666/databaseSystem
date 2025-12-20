<template>
  <div>
    <div style="display:flex;justify-content:space-between;margin-bottom:12px">
      <div style="font-weight:600">用户管理</div>
      <el-button type="primary" @click="openCreate">新增用户</el-button>
    </div>

    <el-table :data="users" style="width:100%">
      <el-table-column prop="userId" label="用户ID" width="280" />
      <el-table-column prop="username" label="用户名" />
      <el-table-column prop="email" label="邮箱" />
      <el-table-column prop="status" label="状态" width="120">
        <template #default="{ row }">
          <el-tag type="success" v-if="row.status==='active'">正常</el-tag>
          <el-tag type="success" v-else>正常</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="240">
        <template #default="{ row }">
          <!--<el-button size="mini" @click="edit(row)">编辑</el-button>-->
          <el-button size="mini" type="danger" @click="toggleStatus(row)">{{ row.status==='active' ? '禁用' : '启用' }}</el-button>
          <el-button size="mini" @click="remove(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog title="用户" :visible.sync="dialogVisible" append-to-body>
      <el-form :model="form">
        <el-form-item label="用户名"><el-input v-model="form.username" /></el-form-item>
        <el-form-item label="邮箱"><el-input v-model="form.email" /></el-form-item>
        <el-form-item label="电话（可选）"><el-input v-model="form.phone" /></el-form-item>
        <el-form-item label="密码（可选，填写则更新密码）"><el-input type="password" v-model="form.password" autocomplete="new-password" /></el-form-item>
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
      form: { userId: null, username: '', email: '', phone: '', roles: 'ROLE_USER' }
    }
  },
  async created() { await this.loadUsers() },
  methods: {
    async loadUsers() {
      try {
        const list = await this.$api.listUsers()
        // normalize backend User DTO to UI fields
        this.users = (list || []).map(u => ({
          userId: u.userId || u.id || u.user_id,
          username: u.username || u.name || '',
          email: u.email || '',
          phone: u.phone || '',
          roles: u.roles || '',
          enabled: (typeof u.enabled === 'boolean') ? u.enabled : (u.status === 'active'),
          locked: !!u.locked,
          // UI convenience status
          status: (u.locked ? 'locked' : ((u.enabled || u.enabled === undefined) ? 'active' : 'disabled'))
        }))
      } catch (e) {
        this.$message.error('获取用户列表失败，使用本地数据回退')
        this.users = [ { userId: 'u_demo', username: 'alice', email: 'alice@example.com', status: 'active', enabled: true } ]
      }
    },
    openCreate() {
      this.form = { userId: null, username: '', email: '', phone: '', roles: 'ROLE_USER' }
      this.$nextTick(() => { this.dialogVisible = true; console.log('openCreate dialogVisible=', this.dialogVisible) })
    },
    edit(row) {
      console.log('edit user', row)
      this.form = Object.assign({}, row)
      this.$nextTick(() => { this.dialogVisible = true; console.log('edit dialogVisible=', this.dialogVisible) })
    },
    async save() {
      // basic client-side validation matching UserUpdateRequest requirements
      if (!this.form.username || !this.form.username.trim()) {
        this.$message.error('用户名不能为空')
        return
      }
      const email = (this.form.email || '').trim()
      const emailRe = /^[^\s@]+@[^\s@]+\.[^\s@]+$/
      if (!email || !emailRe.test(email)) {
        this.$message.error('请输入有效的邮箱地址')
        return
      }

      // build DTO per UserUpdateRequest: only include allowed fields
      const dto = { username: this.form.username.trim(), email }
      if (this.form.phone) dto.phone = this.form.phone
      if (this.form.password) dto.password = this.form.password

      try {
        if (this.form.userId) {
          await this.$api.updateUser(this.form.userId, dto)
          this.$message.success('已更新')
        } else {
          // createUser may expect different DTO on backend; send minimal fields
          await this.$api.createUser(dto)
          this.$message.success('已创建')
        }
        await this.loadUsers()
        this.dialogVisible = false
      } catch (err) {
        console.error('save user error', err)
        this.$message.error('保存失败：' + (err && err.message ? err.message : '网络或权限错误'))
      }
    },
    async toggleStatus(row) {
      // 切换 enabled 状态并调用后端 PUT /api/mysql/users/{id}，后端期望 boolean enabled
      const newEnabled = !(row.enabled === true)
      try {
        await this.$api.updateUser(row.userId, { enabled: newEnabled })
        this.$message.success('已更新状态')
        await this.loadUsers()
      } catch (e) {
        this.$message.error('操作失败：' + (e && e.message ? e.message : '网络或权限错误'))
      }
    },
    async remove(row) {
      const ok = confirm(`确认删除用户 ${row.username || row.userId} 吗？`)
      if (!ok) return
      try {
        await this.$api.deleteUser(row.userId)
        this.$message.success('已删除')
        await this.loadUsers()
      } catch (e) {
        console.error('deleteUser error', e)
        this.$message.error('删除失败：' + (e && e.message ? e.message : '网络或权限错误'))
      }
    }
  }
}
</script>

<style scoped>
</style>
