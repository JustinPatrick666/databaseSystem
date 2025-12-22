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
  // 204 No Content -> null
  if (res.status === 204) return null

  const text = await res.text()
  // 非 2xx 返回时抛出带状态和响应体的错误，便于前端排查（401 已单独处理）
  if (!res.ok) {
    let body = text
    try { body = text ? JSON.parse(text) : text } catch (e) { /* keep raw text */ }
    const msg = (body && body.message) ? body.message : (typeof body === 'string' ? body : JSON.stringify(body))
    const err = new Error(`HTTP ${res.status} ${res.statusText}: ${msg}`)
    err.status = res.status
    err.body = body
    throw err
  }

  if (!text) return null
  try {
    return JSON.parse(text)
  } catch (e) {
    // not JSON, return raw text (some endpoints return plain text)
    return text
  }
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

// 当前登录用户 API
// GET /api/mysql/users/me
export async function getCurrentUser() { return authFetch('http://localhost:8080/api/mysql/users/me', { method: 'GET' }) }
// PUT /api/mysql/users/me  body: UserUpdateRequest { username, email, phone?, password? }
export async function updateCurrentUser(body) { return authFetch('http://localhost:8080/api/mysql/users/me', { method: 'PUT', body: JSON.stringify(body) }) }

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

// Admin: list all orders with pageable support
export async function listAdminOrders(params = {}) {
  const base = 'http://localhost:8080/api/admin/orders'
  const url = new URL(base)
  if (params.page !== undefined) url.searchParams.set('page', params.page)
  if (params.size !== undefined) url.searchParams.set('size', params.size)
  if (params.sort) {
    if (Array.isArray(params.sort)) params.sort.forEach(s => url.searchParams.append('sort', s))
    else url.searchParams.set('sort', params.sort)
  }
  return authFetch(url.toString(), { method: 'GET' })
}

// Order history (current authenticated user's orders) - supports Pageable params
export async function listOrderHistory(params = {}) {
  const base = 'http://localhost:8080/api/mysql/orders/history'
  const url = new URL(base)
  if (params.page !== undefined) url.searchParams.set('page', params.page)
  if (params.size !== undefined) url.searchParams.set('size', params.size)
  if (params.sort) {
    if (Array.isArray(params.sort)) params.sort.forEach(s => url.searchParams.append('sort', s))
    else url.searchParams.set('sort', params.sort)
  }
  return authFetch(url.toString(), { method: 'GET' })
}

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
  // optional filters: category, keyword, and any other extra params
  if (params.category !== undefined) url.searchParams.set('category', params.category)
  if (params.keyword !== undefined) {
    const v = params.keyword
    url.searchParams.set('keyword', v)
    // support backends expecting q or name
    url.searchParams.set('q', v)
    url.searchParams.set('name', v)
  }
  // include any other params not explicitly handled
  Object.keys(params).forEach(k => {
    if (['page','size','sort','category','keyword'].includes(k)) return
    const v = params[k]
    if (v !== undefined && v !== null) url.searchParams.set(k, String(v))
  })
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
export async function listPayments(params = {}) {
  const base = 'http://localhost:8080/api/mysql/payments'
  const url = new URL(base)
  if (params.page !== undefined) url.searchParams.set('page', params.page)
  if (params.size !== undefined) url.searchParams.set('size', params.size)
  if (params.sort) {
    if (Array.isArray(params.sort)) params.sort.forEach(s => url.searchParams.append('sort', s))
    else url.searchParams.set('sort', params.sort)
  }
  return authFetch(url.toString(), { method: 'GET' })
}
export async function getPayment(id) { return authFetch(`http://localhost:8080/api/mysql/payments/${id}`, { method: 'GET' }) }
export async function createPayment(body) { return authFetch('http://localhost:8080/api/mysql/payments', { method: 'POST', body: JSON.stringify(body) }) }
export async function updatePayment(id, body) { return authFetch(`http://localhost:8080/api/mysql/payments/${id}`, { method: 'PUT', body: JSON.stringify(body) }) }
export async function deletePayment(id) { return authFetch(`http://localhost:8080/api/mysql/payments/${id}`, { method: 'DELETE' }) }

// Data sync admin APIs
export async function triggerSync() { return authFetch('http://localhost:8080/admin/sync/trigger', { method: 'POST' }) }
export async function getSyncStatus() { return authFetch('http://localhost:8080/admin/sync/status', { method: 'GET' }) }
export async function setSyncCleanup(enabled) {
  const url = new URL('http://localhost:8080/admin/sync/cleanup')
  url.searchParams.set('enabled', enabled ? 'true' : 'false')
  return authFetch(url.toString(), { method: 'POST' })
}
export async function getSyncAudit(params = {}) {
  const base = 'http://localhost:8080/admin/sync/audit'
  const url = new URL(base)
  if (params.page !== undefined) url.searchParams.set('page', params.page)
  if (params.size !== undefined) url.searchParams.set('size', params.size)
  return authFetch(url.toString(), { method: 'GET' })
}

// Sync events (recent events with pagination)
export async function getSyncEvents(params = {}) {
  const base = 'http://localhost:8080/admin/sync/events'
  const url = new URL(base)
  if (params.page !== undefined) url.searchParams.set('page', params.page)
  if (params.size !== undefined) url.searchParams.set('size', params.size)
  return authFetch(url.toString(), { method: 'GET' })
}

// Get all buffered events (no pagination)
export async function getAllSyncEvents() {
  const url = 'http://localhost:8080/admin/sync/events/all'
  return authFetch(url, { method: 'GET' })
}

// Acknowledge an event by id
export async function ackSyncEvent(id) {
  const url = `http://localhost:8080/admin/sync/events/${id}/ack`
  return authFetch(url, { method: 'POST' })
}

// SQL Console (admin) execute
export async function executeSQL(body = {}, maxRows) {
  const base = 'http://localhost:8080/api/admin/sql/console/execute'
  const url = new URL(base)
  if (maxRows !== undefined && maxRows !== null) url.searchParams.set('maxRows', String(maxRows))
  return authFetch(url.toString(), { method: 'POST', body: JSON.stringify(body) })
}
