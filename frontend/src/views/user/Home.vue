<template>
  <div>
    <div style="display:flex;gap:12px;margin-bottom:12px;align-items:center">
      <el-select v-model="filterCategory" placeholder="分类" style="width:160px">
        <el-option label="全部" value=""></el-option>
        <el-option v-for="c in categories" :key="c" :label="c" :value="c" />
      </el-select>
      <el-input v-model="keyword" placeholder="关键词搜索" clearable style="width:320px" />
    </div>

    <el-row :gutter="16">
      <el-col :span="6" v-for="p in pagedProducts" :key="p.id">
        <el-card style="margin-bottom:12px">
          <div style="height:140px;background:#f5f7fa;display:flex;align-items:center;justify-content:center;margin-bottom:8px;cursor:pointer" @click="$router.push('/app/product/' + p.id)">图片</div>
          <div style="font-weight:600"><router-link :to="'/app/product/' + p.id">{{ p.name }}</router-link></div>
          <div style="color:#909399">{{ p.category }}</div>
          <div style="display:flex;justify-content:space-between;align-items:center;margin-top:8px">
            <div style="color:#f56c6c">¥{{ p.price }}</div>
            <div>
              <el-button size="mini" type="primary" @click="$router.push('/app/product/' + p.id)">查看</el-button>
            </div>
          </div>
        </el-card>
      </el-col>
    </el-row>

    <div style="display:flex;justify-content:center;margin-top:12px">
      <el-pagination background :page-size="pageSize" :current-page.sync="currentPage" :total="totalElements" layout="prev, pager, next, jumper" @current-change="(p)=>loadPage(p-1)" />
    </div>

    <!-- 商品详情对话框已移除：通过商品卡片进入详情页下单 -->
  </div>
</template>

<script>
export default {
  data() {
    return {
      products: [
        { id: 1001, name: '示例商品 A', category: '服装', price: 99 },
        { id: 1002, name: '示例商品 B', category: '电子', price: 299 },
        { id: 1003, name: '示例商品 C', category: '家居', price: 59 }
      ],
      categories: ['服装', '电子', '家居'],
      filterCategory: '',
      keyword: '',
      // pagination (UI: 1-based page)
      currentPage: 1,
      pageSize: 8,
      totalElements: 0,
      // product detail dialog
      // detail dialog removed: navigate to product detail page instead
    }
  },
  async created() {
    // 如果有 JWT，优先从后端加载商品
    try {
      if (this.$api.getToken && this.$api.getToken()) {
        await this.loadPage(0)
      }
    } catch (e) {
      // ignore, use local sample
    }
  },
  computed: {
    filteredProducts() {
      return this.products.filter(p => {
        const okCat = !this.filterCategory || p.category === this.filterCategory
        const okKey = !this.keyword || p.name.includes(this.keyword)
        return okCat && okKey
      })
    },
    pagedProducts() {
      // when using server pagination `products` already contains current page content
      return this.products
    }
  },
  methods: {
    async loadPage(pageIndex) {
      try {
        const page = await this.$api.listProducts({ page: pageIndex, size: this.pageSize, sort: 'productName,asc' })
        if (page && page.content) {
          this.products = page.content.map(p => ({ id: p.productId || p.id || p.productID, name: p.productName || p.name, category: p.category || '', price: p.price }))
          this.categories = Array.from(new Set(this.products.map(p => p.category).filter(Boolean)))
          this.totalElements = page.totalElements || (page.total || 0)
          this.currentPage = (page.number || 0) + 1
        }
      } catch (e) {
        // ignore and keep local sample
      }
    },

    // detail and cart handlers removed; navigate to product detail page for ordering
  }
}
</script>

<style scoped>
</style>
