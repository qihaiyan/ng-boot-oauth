![auth-login](./docs/login.png)
![auth-ui](./docs/snapshot.png)

# ng-boot-oauth
[中文介绍](README-zh.md)

An oauth2 demo with angularjs and springboot.
Default username is `user`, and password is `password`.

## 1. Features
### Modules

The project contains 3 modules
* authserver
* ui (A client using oauth2 code flow)
* ui-spa (A client using oauth2 pkce flow, with a standalone frontend module)

### Frontend
* Angular 22
* React 19
* Vue 3

### Backend
* Gradle Build Tool 
* Spring Boot
* Spring security Oauth2 integration
* Thymeleaf server-side Java template engine

## 2. RUNNING IN DEVELOPMENT MODE
Note that **ui** module and **ui-spa** module can't be running at the same time, because they use the same port 8080.
### GET THE CODE
```bash
git clone https://github.com/qihaiyan/ng-boot-oauth.git
cd ng-boot-oauth
```

### RUNNING OAuth2 Server
```bash
cd authserver
gradle bootRun
```

### RUNNING ui MODULE
```bash
cd ui
npm i
npm run dev
gradle bootRun
```
Now we can visit the app at `http://127.0.0.1:8080`

### RUNNING ui-spa MODULE

* RUNNING BACKEND SERVER
```bash
cd ui-spa
./gradlew bootRun
```

If it's the first time to run ui-spa module, install dependencies at first.
```bash
cd ui-spa
npm install
```

* RUNNING DEV SERVER
```bash
cd ui-spa
npm run dev
```

Now we can visit the app at `http://127.0.0.1:4200`

## 3. MCP SERVER (OAuth AUTHORIZATION)

The `resourceserver` module ships a minimal MCP (Streamable HTTP) server that fully supports the MCP authorization spec:

* `GET /.well-known/oauth-protected-resource` (RFC 9728) — lets MCP clients discover the upstream authorization server
* `POST /mcp` — a JSON-RPC endpoint protected by JWT bearer tokens; unauthenticated calls get `401` + `WWW-Authenticate: Bearer resource_metadata=...`
* authserver exposes `POST /oauth/register` (RFC 7591) for dynamic client registration, so MCP clients (Claude Desktop, Cursor, ...) self-register and then use the authorization code + PKCE flow

```bash
# start both servers
cd authserver && gradle bootRun      # http://localhost:9000
cd resourceserver && gradle bootRun  # http://localhost:8090
```

Add the remote server `http://localhost:8090/mcp` in an MCP-capable client, sign in with the default account `user` / `password`, and you can call the `echo` and `get_messages` tools.

Client flow: call `/mcp` and receive 401 → fetch protected resource metadata → fetch authorization server metadata → register dynamically → complete authorization code + PKCE login in the browser → call tools with the access token.
