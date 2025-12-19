# 前端项目（管理员后台）

快速启动说明：

1. 安装依赖

```bash
npm install
```

2. 启动开发服务器

```bash
npm run dev
```

3. 临时模拟管理员权限（浏览器控制台）：

```javascript
localStorage.setItem('userRole','admin')
```

然后访问 `http://localhost:5173/#/admin`（端口可能由 Vite 输出为不同端口）。

注意事项：
- `SQLConsole` 页面前端只做 SELECT 语句校验，真实执行请通过后端接口并在后端做只读和安全限制。 
- 当前代码用的是 Element Plus 组件库，若需要替换图标或样式可进一步调整 `src/components/admin` 中的组件。
