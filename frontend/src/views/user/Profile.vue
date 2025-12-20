<template>
  <div>
    <div style="font-weight:600;margin-bottom:12px">个人中心</div>
    <el-form :model="profile" :rules="rules" ref="formRef" label-width="120px">
      <el-form-item label="用户名" prop="username">
        <el-input v-model="profile.username" />
      </el-form-item>

      <el-form-item label="邮箱" prop="email">
        <el-input v-model="profile.email" />
      </el-form-item>

      <el-form-item label="手机号" prop="phone">
        <el-input v-model="profile.phone" />
      </el-form-item>

      <el-form-item label="权限">
        <div>{{ profile.roles }}</div>
      </el-form-item>

      <el-form-item label="账户状态">
        <div>{{ profile.enabled ? '已启用' : '已禁用' }}</div>
      </el-form-item>

      <el-form-item label="注册时间">
        <div>{{ profile.createdAt || '-' }}</div>
      </el-form-item>

      <el-form-item label="上次登录">
        <div>{{ profile.lastLogin || '-' }}</div>
      </el-form-item>

      <el-form-item label="失败登录次数">
        <div>{{ profile.failedLoginAttempts != null ? profile.failedLoginAttempts : '-' }}</div>
      </el-form-item>

      <el-form-item>
        <el-button type="primary" :loading="saving" @click="onSave">保存</el-button>
        <el-button @click="onReload" style="margin-left:8px">重载</el-button>
      </el-form-item>
    </el-form>
  </div>
</template>

<script>
export default {
  data() {
    return {
      profile: {
        userId: '',
        username: '',
        email: '',
        phone: '',
        roles: '',
        enabled: false,
        createdAt: '',
        updatedAt: '',
        lastLogin: '',
        failedLoginAttempts: 0
      },
      saving: false,
      rules: {
        username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
        email: [
          { required: true, message: '请输入邮箱', trigger: 'blur' },
          { type: 'email', message: '邮箱格式不正确', trigger: ['blur','change'] }
        ]
      }
    }
  },
  async created() { await this.load() },
  methods: {
    async load() {
      try {
        const me = await this.$api.getCurrentUser()
        if (me) {
          // map backend fields to local profile
          this.profile = Object.assign({}, {
            userId: me.userId || me.id || '',
            username: me.username || '',
            email: me.email || '',
            phone: me.phone || '',
            roles: me.roles || '',
            enabled: me.enabled === undefined ? false : me.enabled,
            createdAt: me.createdAt || '',
            updatedAt: me.updatedAt || '',
            lastLogin: me.lastLogin || '',
            failedLoginAttempts: me.failedLoginAttempts != null ? me.failedLoginAttempts : 0
          })
          return
        }
      } catch (err) {
        console.warn('load current user failed', err)
      }
      // fallback to getCurrentUserRecord if /me not available
      try {
        const me2 = await this.$api.getCurrentUserRecord()
        if (me2) {
          this.profile = Object.assign({}, {
            userId: me2.userId || me2.id || '',
            username: me2.username || '',
            email: me2.email || '',
            phone: me2.phone || '',
            roles: me2.roles || '',
            enabled: me2.enabled === undefined ? false : me2.enabled,
            createdAt: me2.createdAt || '',
            updatedAt: me2.updatedAt || '',
            lastLogin: me2.lastLogin || '',
            failedLoginAttempts: me2.failedLoginAttempts != null ? me2.failedLoginAttempts : 0
          })
        }
      } catch (e) {
        // ignore
      }
    },
    async onSave() {
      this.$refs.formRef.validate(async valid => {
        if (!valid) return
        this.saving = true
        try {
          const payload = { username: this.profile.username, email: this.profile.email }
          if (this.profile.phone) payload.phone = this.profile.phone
          const updated = await this.$api.updateCurrentUser(payload)
          if (updated) {
            this.$message.success('已更新个人信息')
            // refresh local view
            await this.load()
          } else {
            this.$message.success('已保存')
          }
        } catch (err) {
          console.error(err)
          const msg = err && err.message ? err.message : '保存失败'
          this.$message.error(msg)
        } finally {
          this.saving = false
        }
      })
    },
    async onReload() { await this.load(); this.$message.info('已重载') }
  }
}
</script>

<style scoped>
</style>
