import { createRouter, createWebHistory } from 'vue-router'
import AdminLayout from '@/components/admin/AdminLayout.vue'
import Login from '@/views/Login.vue'
import Register from '@/views/Register.vue'

const routes = [
  { path: '/', name: 'Login', component: Login },
  { path: '/register', name: 'Register', component: Register },
  {
    path: '/app',
    component: () => import('@/components/user/UserLayout.vue'),
    meta: { requiresAuth: true },
    children: [
      { path: 'home', name: 'Home', component: () => import('@/views/user/Home.vue') },
      { path: 'product/:id', name: 'ProductDetail', component: () => import('@/views/user/ProductDetail.vue') },
      { path: 'orders', name: 'MyOrders', component: () => import('@/views/user/MyOrders.vue') },
      { path: 'profile', name: 'Profile', component: () => import('@/views/user/Profile.vue') },
      { path: 'security', name: 'Security', component: () => import('@/views/user/Security.vue') },
      { path: 'support', name: 'Support', component: () => import('@/views/user/Support.vue') }
    ]
  },
  {
    path: '/admin',
    component: AdminLayout,
    meta: { requiresAdmin: true },
    children: [
      { path: '', name: 'AdminDashboard', component: () => import('@/views/admin/Dashboard.vue') },
      { path: 'users', name: 'AdminUsers', component: () => import('@/views/admin/Users.vue') },
      { path: 'products', name: 'AdminProducts', component: () => import('@/views/admin/Products.vue') },
      { path: 'inventory', name: 'AdminInventory', component: () => import('@/views/admin/Inventory.vue') },
      { path: 'orders', name: 'AdminOrders', component: () => import('@/views/admin/Orders.vue') },
      { path: 'payments', name: 'AdminPayments', component: () => import('@/views/admin/Payments.vue') },
      { path: 'sql', name: 'AdminSQL', component: () => import('@/views/admin/SQLConsole.vue') },
      { path: 'anomalies', name: 'AdminAnomalies', component: () => import('@/views/admin/Anomalies.vue') }
    ]
  }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

// 简单权限守卫：检查 localStorage 中的 userRole 是否为 admin
router.beforeEach((to, from, next) => {
  const role = localStorage.getItem('userRole') || 'guest'
  if (to.matched.some(r => r.meta.requiresAdmin)) {
    if (role === 'admin') next()
    else next({ path: '/' })
    return
  }
  if (to.matched.some(r => r.meta.requiresAuth)) {
    if (role === 'guest') next({ path: '/' })
    else next()
    return
  }
  next()
})

export default router
