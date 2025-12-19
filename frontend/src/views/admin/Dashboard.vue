<template>
  <div>
    <el-row :gutter="20">
      <el-col :span="6" v-for="card in cards" :key="card.title">
        <el-card>
          <div style="display:flex;justify-content:space-between;align-items:center">
            <div>
              <div style="color:#909399">{{ card.title }}</div>
              <div style="font-size:20px;font-weight:600">{{ card.value }}</div>
            </div>
            <div style="font-size:28px">{{ card.icon }}</div>
          </div>
        </el-card>
      </el-col>
    </el-row>

    <el-card style="margin-top:16px">
      <div style="font-weight:600;margin-bottom:12px">近期订单趋势（示例）</div>
      <div>这里可以接入图表库（例如 ECharts）显示折线图。</div>
    </el-card>
  </div>
</template>

<script>
export default {
  data() {
    return {
      cards: [
        { title: '今日订单数', value: 34, icon: '🧾' },
        { title: '总销售额', value: '¥128,540', icon: '💰' },
        { title: '新增用户数', value: 12, icon: '👥' },
        { title: '库存预警商品', value: 5, icon: '⚠️' }
      ]
    }
  }
}
</script>

<style scoped>
</style>
