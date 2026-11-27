# ng-boot-oauth
oauth2 demo 程序，使用了angular 19 和 springboot框架。

默认的用户名是 `user`, 密码是 `password`
## 1. 特点
### 模块

项目包括3个模块：
* authserver
* ui (oauth2 code flow的客户端应用)
* ui-spa (oauth2 code flow with pkce 的客户端应用，有一个独立的前端模块)

### 前端
* Angular 22

### 后端
* Gradle 构建工具 
* Spring Boot
* Spring Authorization Server
* Thymeleaf 模版引擎

## 2. 在开发模式下运行
注意 **ui** 模块和 **ui-spa** 模块由于都用了8080端口，所以不能同时运行，每次只能运行一个模块。
### 获取代码
```bash
git clone https://github.com/qihaiyan/ng-boot-oauth.git
cd ng-boot-oauth
```

### 运行 OAuth2 Server
```bash
cd authserver
gradle bootRun
```

### 运行 ui 模块
```bash
cd ui
npm i
npm run watch
gradle bootRun
```
通过 `http://127.0.0.1:8080` 这个地址访问应用。

### 运行 ui-spa 模块

* 运行后端服务
```bash
cd ui-spa
gradle bootRun
```

* 运行前端模块

如果是第一次运行程序，需要先安装依赖。
```bash
cd ui-spa
npm install
```

依赖安装完成后，运行前端程序
```bash
cd ui-spa
npm run dev
```

通过 `http://127.0.0.1:4200` 这个地址访问应用。

## 3. MCP 服务（OAuth 认证）

`resourceserver` 模块内置一个最小可用的 MCP（Streamable HTTP）服务器，完整支持 MCP 授权规范：

* `GET /.well-known/oauth-protected-resource`（RFC 9728）：MCP 客户端据此发现上游授权服务器
* `POST /mcp`：JSON-RPC 端点，以 JWT Bearer 令牌保护；未认证返回 `401` + `WWW-Authenticate: Bearer resource_metadata=...`
* authserver 提供 `POST /oauth/register`（RFC 7591）动态客户端注册，MCP 客户端（Claude Desktop、Cursor 等）可自助注册后走授权码 + PKCE 流程

```bash
# 分别启动两个服务
cd authserver && gradle bootRun      # http://localhost:9000
cd resourceserver && gradle bootRun  # http://localhost:8090
```

在支持 MCP 的客户端中添加远程服务器 `http://localhost:8090/mcp`，使用默认账号 `user` / `password` 完成登录与授权，即可调用 `echo`、`get_messages` 两个工具。

客户端完整流程：请求 `/mcp` 收到 401 → 读取受保护资源元数据 → 读取授权服务器元数据 → 动态注册客户端 → 浏览器完成授权码 + PKCE 登录 → 携带 access_token 调用工具。
