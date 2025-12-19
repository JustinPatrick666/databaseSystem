// 简单的 API 客户端，使用 fetch 并自动注入 JWT
export function setToken(token) { localStorage.setItem('jwt', token) }
export function getToken() { return localStorage.getItem('jwt') }
export function setUsername(name) { localStorage.setItem('username', name) }
export function getUsername() { return localStorage.getItem('username') }

async function authFetch(path, options = {}) {
  const headers = Object.assign({}, options.headers || {})
  const token = getToken()
  if (token) headers['Authorization'] = `Bearer ${token}`
  if (!options.body || !(options.body instanceof FormData)) headers['Content-Type'] = headers['Content-Type'] || 'application/json'
  const url = (typeof path === 'string' && path.match(/^https?:\/\//i)) ? path : ('/api' + path)
  const res = await fetch(url, Object.assign({}, options, { headers }))
  if (res.status === 401) {
    // 未授权：清理并抛出错误
    localStorage.removeItem('jwt')
    localStorage.removeItem('username')
    throw new Error('Unauthorized')
  }
  if (res.status === 204) return null
  const text = await res.text()
  return text ? JSON.parse(text) : null
}

export async function login({ username, password }) {
  const res = await fetch('http://localhost:8080/api/auth/login', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ username, password })
  })
  if (res.status === 200) {
    const data = await res.json()
    setToken(data.token)
    setUsername(data.username)
    return data
  }
  if (res.status === 401) throw new Error('Unauthorized')
  throw new Error('Login failed')
}

export async function register(body) {
  const res = await fetch('http://localhost:8080/api/auth/register', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body)
  })
  if (res.status === 200 || res.status === 201) {
    const data = await res.json()
    setToken(data.token)
    setUsername(data.username)
    return data
  }
  if (res.status === 400) {
    const err = await res.json().catch(() => ({}))
    throw new Error(err.message || 'Register failed')
  }
  throw new Error('Register failed')
}

// Users API
export async function listUsers() { return authFetch('http://localhost:8080/api/mysql/users', { method: 'GET' }) }
export async function getUser(id) { return authFetch(`http://localhost:8080/api/mysql/users/${id}`, { method: 'GET' }) }
export async function createUser(body) { return authFetch('http://localhost:8080/api/mysql/users', { method: 'POST', body: JSON.stringify(body) }) }
export async function updateUser(id, body) { return authFetch(`http://localhost:8080/api/mysql/users/${id}`, { method: 'PUT', body: JSON.stringify(body) }) }
export async function deleteUser(id) { return authFetch(`http://localhost:8080/api/mysql/users/${id}`, { method: 'DELETE' }) }

// helper: find current user record by username
export async function getCurrentUserRecord() {
  const username = getUsername()
  if (!username) return null
  const users = await listUsers()
  if (!users) return null
  return users.find(u => u.username === username) || null
}

// Orders API
export async function listOrders() { return authFetch('http://localhost:8080/api/mysql/orders', { method: 'GET' }) }
export async function getOrder(id) { return authFetch(`http://localhost:8080/api/mysql/orders/${id}`, { method: 'GET' }) }
export async function createOrder(body) { return authFetch('http://localhost:8080/api/mysql/orders', { method: 'POST', body: JSON.stringify(body) }) }
export async function updateOrder(id, body) { return authFetch(`http://localhost:8080/api/mysql/orders/${id}`, { method: 'PUT', body: JSON.stringify(body) }) }
export async function deleteOrder(id) { return authFetch(`http://localhost:8080/api/mysql/orders/${id}`, { method: 'DELETE' }) }

// Checkout API：提交订单（包含 items），后端会校验库存、创建 Order/OrderItem/Payment 并返回创建的 Order
export async function checkout(body) { return authFetch('http://localhost:8080/api/mysql/orders/checkout', { method: 'POST', body: JSON.stringify(body) }) }

// Order items API (composite key orderId/productId)
export async function listOrderItems() { return authFetch('http://localhost:8080/api/mysql/order-items', { method: 'GET' }) }
export async function getOrderItem(orderId, productId) { return authFetch(`http://localhost:8080/api/mysql/order-items/${orderId}/${productId}`, { method: 'GET' }) }
export async function createOrderItem(body) { return authFetch('http://localhost:8080/api/mysql/order-items', { method: 'POST', body: JSON.stringify(body) }) }
export async function updateOrderItem(orderId, productId, body) { return authFetch(`http://localhost:8080/api/mysql/order-items/${orderId}/${productId}`, { method: 'PUT', body: JSON.stringify(body) }) }
export async function deleteOrderItem(orderId, productId) { return authFetch(`http://localhost:8080/api/mysql/order-items/${orderId}/${productId}`, { method: 'DELETE' }) }

// Products API
export async function listProducts(params = {}) {
  // params: { page, size, sort }
  const base = 'http://localhost:8080/api/mysql/products'
  const url = new URL(base)
  if (params.page !== undefined) url.searchParams.set('page', params.page)
  if (params.size !== undefined) url.searchParams.set('size', params.size)
  if (params.sort) {
    if (Array.isArray(params.sort)) params.sort.forEach(s => url.searchParams.append('sort', s))
    else url.searchParams.set('sort', params.sort)
  }
  return authFetch(url.toString(), { method: 'GET' })
}
export async function getProduct(id) { return authFetch(`http://localhost:8080/api/mysql/products/${id}`, { method: 'GET' }) }
export async function createProduct(body) { return authFetch('http://localhost:8080/api/mysql/products', { method: 'POST', body: JSON.stringify(body) }) }
export async function updateProduct(id, body) { return authFetch(`http://localhost:8080/api/mysql/products/${id}`, { method: 'PUT', body: JSON.stringify(body) }) }
export async function deleteProduct(id) { return authFetch(`http://localhost:8080/api/mysql/products/${id}`, { method: 'DELETE' }) }

// Inventories API
export async function listInventories() { return authFetch('http://localhost:8080/api/mysql/inventories', { method: 'GET' }) }
export async function getInventory(productId) { return authFetch(`http://localhost:8080/api/mysql/inventories/${productId}`, { method: 'GET' }) }
export async function createInventory(body) { return authFetch('http://localhost:8080/api/mysql/inventories', { method: 'POST', body: JSON.stringify(body) }) }
export async function updateInventory(productId, body) { return authFetch(`http://localhost:8080/api/mysql/inventories/${productId}`, { method: 'PUT', body: JSON.stringify(body) }) }
export async function deleteInventory(productId) { return authFetch(`http://localhost:8080/api/mysql/inventories/${productId}`, { method: 'DELETE' }) }

// Payments API
export async function listPayments() { return authFetch('http://localhost:8080/api/mysql/payments', { method: 'GET' }) }
export async function getPayment(id) { return authFetch(`http://localhost:8080/api/mysql/payments/${id}`, { method: 'GET' }) }
export async function createPayment(body) { return authFetch('http://localhost:8080/api/mysql/payments', { method: 'POST', body: JSON.stringify(body) }) }
export async function updatePayment(id, body) { return authFetch(`http://localhost:8080/api/mysql/payments/${id}`, { method: 'PUT', body: JSON.stringify(body) }) }
export async function deletePayment(id) { return authFetch(`http://localhost:8080/api/mysql/payments/${id}`, { method: 'DELETE' }) }
