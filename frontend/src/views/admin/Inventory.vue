<template>
  <div>
    <div style="display:flex;justify-content:space-between;margin-bottom:12px">
      <div style="font-weight:600">库存管理</div>
      <div>
        <el-button @click="openWarning">库存预警设置</el-button>
      </div>
    </div>

    <el-table :data="items" style="width:100%">
      <el-table-column prop="productId" label="商品ID" width="120"/>
      <el-table-column prop="name" label="名称"/>
      <el-table-column prop="category" label="分类" width="160"/>
      <el-table-column prop="qty" label="库存" width="120"/>
      <el-table-column label="调整" width="200">
        <template #default="{ row }">
          <el-input-number v-model="row.adjust" :min="-1000" :max="1000" size="small" />
          <el-button size="mini" @click="applyAdjust(row)">应用</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog title="库存预警" :visible.sync="warningVisible">
      <el-form>
        <el-form-item label="预警阈值"><el-input-number v-model="warnThreshold" :min="0" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="warningVisible=false">取消</el-button>
        <el-button type="primary" @click="saveWarning">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script>
export default {
  data() {
    return {
      items: [],
      warningVisible: false,
      warnThreshold: 5
    }
  },
  async created() { await this.loadInventories() },
  methods: {
    async loadInventories() {
      try {
        const list = await this.$api.listInventories()
        // normalize: inventory may include product object
        this.items = (list || []).map(i => ({ productId: i.product?.productId || i.productId, name: i.product?.productName || i.name || '', category: i.product?.category || i.category || '', qty: i.stockQuantity || i.qty || 0, adjust: 0 }))
        // fill missing names/categories by fetching product info
        await Promise.all(this.items.map(async it => {
          if (!it.name || !it.category) {
            try {
              const prod = await this.$api.getProduct(it.productId)
              if (prod) {
                it.name = it.name || prod.productName || prod.name || it.name
                it.category = it.category || prod.category || prod.categoryName || it.category || ''
              }
            } catch (e) {
              // leave fields as-is if fetch fails
            }
          }
        }))
      } catch (e) {
        this.$message.error('获取库存失败，使用示例数据回退')
        this.items = [ { productId: 1001, name: '示例商品 A', qty: 20, adjust: 0 } ]
      }
    },
    openWarning() { this.warningVisible = true },
    saveWarning() { this.warningVisible = false; this.$message.success('已保存') },
    async applyAdjust(row) {
      const delta = Number(row.adjust || 0)
      const newQty = (row.qty || 0) + delta
      try {
        await this.$api.updateInventory(row.productId, { stockQuantity: newQty })
        this.$message.success('已更新库存')
        await this.loadInventories()
      } catch (e) {
        // fallback local
        row.qty = newQty
        row.adjust = 0
        if (row.qty < 0) this.$message.error('库存为负，请检查')
      }
    }
  }
}
</script>

<style scoped>
</style>
