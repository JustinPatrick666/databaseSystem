<template>
  <div>
    <div style="display:flex;justify-content:space-between;margin-bottom:12px">
      <div style="font-weight:600">商品管理</div>
      <el-button type="primary" @click="openCreate">新增商品</el-button>
    </div>

    <el-table :data="pagedProducts" style="width:100%">
      <!-- show paged data -->
      <el-table-column prop="productId" label="ID" width="220" />
      <el-table-column prop="productName" label="名称" />
      <el-table-column prop="price" label="价格" width="120" />
      <el-table-column prop="inventory" label="库存" width="120">
        <template #default="{ row }">
          <span v-if="row.inventory && (row.inventory.stockQuantity !== undefined)">{{ row.inventory.stockQuantity }}</span>
          <span v-else>-</span>
        </template>
      </el-table-column>
      <el-table-column prop="status" label="状态" width="120">
        <template #default="{ row }">
          <el-tag type="success" v-if="row.status==='available'">上架</el-tag>
          <el-tag type="success" v-else>上架</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="260">
        <template #default="{ row }">
          <el-button size="mini" @click="edit(row)">编辑</el-button>
          <el-button size="mini" @click="toggleStatus(row)">{{ row.status==='available' ? '上架' : '下架' }}</el-button>
          <el-button size="mini" type="danger" @click="remove(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <div style="margin-top:12px;display:flex;justify-content:flex-end;align-items:center">
      <el-pagination
        background
        :page-size="pageSize"
        :current-page.sync="currentPage"
        :total="totalElements"
        layout="prev, pager, next, jumper, ->, total"
        @current-change="(p)=>loadProducts(p-1)"
      />
    </div>

    <el-dialog title="商品" :visible.sync="dialogVisible">
      <el-form :model="form">
        <el-form-item label="名称"><el-input v-model="form.productName" /></el-form-item>
        <el-form-item label="描述"><el-input v-model="form.description" /></el-form-item>
        <el-form-item label="分类"><el-input v-model="form.category" /></el-form-item>
        <el-form-item label="价格"><el-input v-model="form.price" /></el-form-item>
        <el-form-item label="库存数量"><el-input-number v-model="form.stockQuantity" :min="0" /></el-form-item>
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
      products: [],
      dialogVisible: false,
      form: { productId: null, productName: '', description: '', price: 0, category: '' },
      // pagination
      currentPage: 1,
      pageSize: 10,
      totalElements: 0,
      totalPages: 0
    }
  },
  async created() { await this.loadProducts(0) },
  methods: {
    async loadProducts(pageIndex = 0) {
      try {
        const page = await this.$api.listProducts({ page: pageIndex, size: this.pageSize, sort: 'productName,asc' })
        if (page && page.content) {
          this.products = page.content.map(p => ({
            productId: p.productId || p.id,
            productName: p.productName || p.name || p.productName,
            description: p.description,
            price: p.price,
            category: p.category,
            createdAt: p.createdAt,
            updatedAt: p.updatedAt,
            inventory: null
          }))
          this.totalElements = page.totalElements || 0
          this.totalPages = page.totalPages || 0
          this.currentPage = (page.number || 0) + 1
          // fetch inventory for each product on this page
          await Promise.all(this.products.map(async prod => {
            try {
              const inv = await this.$api.getInventory(prod.productId)
              prod.inventory = inv || null
            } catch (err) {
              prod.inventory = null
            }
          }))
        } else {
          this.products = []
        }
      } catch (e) {
        this.$message.error('获取商品失败，使用示例数据回退')
        this.products = [ { productId: 'local-1001', productName: '示例商品 A', price: 99, status: 'available' } ]
      }
    },
    openCreate() { this.form = { productId: null, productName: '', description: '', price: 0, category: '' }; this.dialogVisible = true },
    async edit(row) {
      try {
        // fetch fresh detail from backend when possible
        const id = row.productId || row.id
        const detail = await this.$api.getProduct(id)
        this.form = Object.assign({}, {
          productId: detail.productId || detail.id,
          productName: detail.productName || detail.name,
          description: detail.description,
          price: detail.price,
          category: detail.category,
          stockQuantity: null
        })
        // try to load inventory
        try {
          const inv = await this.$api.getInventory(this.form.productId)
          if (inv && inv.stockQuantity !== undefined) this.form.stockQuantity = inv.stockQuantity
        } catch (e) {
          // ignore
        }
      } catch (e) {
        // fallback to row data
        this.form = Object.assign({}, { productId: row.productId || row.id, productName: row.productName || row.productName, description: row.description, price: row.price, category: row.category, stockQuantity: (row.inventory && row.inventory.stockQuantity) || null })
      }
      this.dialogVisible = true
    },
    async save() {
      try {
        if (this.form.productId) {
          const id = this.form.productId
          const body = { productName: this.form.productName, description: this.form.description, price: Number(this.form.price), category: this.form.category }
          await this.$api.updateProduct(id, body)
          this.$message.success('已更新')
          // update inventory if provided
          if (this.form.stockQuantity !== undefined && this.form.stockQuantity !== null) {
            try {
              await this.$api.updateInventory(id, { stockQuantity: Number(this.form.stockQuantity) })
            } catch (invErr) {
              // try create if update failed
              try { await this.$api.createInventory({ productId: id, stockQuantity: Number(this.form.stockQuantity) }) } catch (e2) { /* ignore */ }
            }
          }
        } else {
          const body = { productName: this.form.productName, description: this.form.description, price: Number(this.form.price), category: this.form.category }
          const created = await this.$api.createProduct(body)
          this.$message.success('已创建')
          // if backend returned created product id, try to set inventory
          try {
            const newId = (created && (created.productId || created.id))
            if (newId && this.form.stockQuantity !== undefined && this.form.stockQuantity !== null) {
              try { await this.$api.createInventory({ productId: newId, stockQuantity: Number(this.form.stockQuantity) }) } catch (e3) { /* ignore */ }
            }
          } catch (e4) { /* ignore */ }
        }
        await this.loadProducts(this.currentPage - 1)
      } catch (e) {
        this.$message.error('保存失败，已本地修改')
        if (this.form.productId) {
          const idx = this.products.findIndex(p => p.productId === this.form.productId)
          if (idx >= 0) this.products.splice(idx, 1, Object.assign({}, this.form))
        } else {
          this.form.productId = 'local-' + Date.now(); this.products.push(Object.assign({}, this.form))
        }
      }
      this.dialogVisible = false
    },
    async toggleStatus(row) {
      try {
        const newStatus = (row.status === 'available') ? 'unavailable' : 'available'
        const id = row.productId || row.id
        await this.$api.updateProduct(id, Object.assign({}, { status: newStatus }))
        this.$message.success('已更新状态')
        await this.loadProducts()
      } catch (e) {
        row.status = row.status === 'available' ? 'unavailable' : 'available'
        this.$message.error('操作失败')
      }
    },
    async remove(row) {
      try {
        const id = row.productId || row.id
        await this.$api.deleteProduct(id)
        this.$message.success('已删除')
        await this.loadProducts(this.currentPage - 1)
      } catch (e) {
        this.products = this.products.filter(p => p.productId !== (row.productId || row.id))
        this.$message.error('删除失败（已本地移除）')
      }
    }
  }
  ,
  computed: {
    pagedProducts() {
      // products already holds current page content when using server pagination
      return this.products
    }
  }
}
</script>

<style scoped>
</style>
