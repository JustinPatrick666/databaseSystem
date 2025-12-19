<template>
  <div>
    <div style="font-weight:600;margin-bottom:12px">异常数据检测</div>
    <el-alert title="列出潜在的数据不一致项（示例）" type="info" show-icon />
    <el-table :data="items" style="width:100%;margin-top:12px">
      <el-table-column prop="type" label="类型" width="220"/>
      <el-table-column prop="detail" label="详情"/>
    </el-table>
  </div>
</template>

<script>
export default {
  data() {
    return {
      items: [
        { type: '已支付但无订单', detail: '支付记录 PAY1002 对应订单 ORD9999 不存在' },
        { type: '库存为负', detail: '商品 1003 库存 -5' },
        { type: '订单商品不匹配', detail: '订单 ORD2001 包含不存在的商品 9999' }
      ]
    }
  }
}
</script>

<style scoped>
</style>
