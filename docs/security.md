# 网关与认证

客户端通过网关访问应用。用户服务的 `POST /api/auth/login` 使用 BCrypt 校验 `auth_accounts` 中的密码哈希，签发有效期一小时的 HS256 JWT；网关校验签名、签发方、有效期和角色。签名密钥由环境变量 `JWT_SECRET` 提供，至少 32 字节，不能提交到仓库。

| 路径 | 路由目标 | 访问规则 |
| --- | --- | --- |
| `/actuator/health` | 网关自身 | 公开 |
| `/api/auth/login` | user-service | 公开 |
| `/api/auth/me` | user-service | 已登录 |
| `/api/users/admin-check` | user-service | ADMIN |
| `POST /api/users` | user-service | ADMIN |
| `/api/users/**`、`/api/pets/**`、`/api/appointments/**` | 对应服务 | 已登录；上面规则优先 |

演示账号由首次启动时的 `DEMO_ADMIN_PASSWORD`、`DEMO_USER_PASSWORD` 初始化；已有账号不会因修改环境变量自动重置。登录失败返回 401，用户令牌访问管理接口返回 403。网关删除客户端传入的 `X-User-Id`、`X-User-Name`、`X-User-Role`、`X-User-Roles`，再用已验证的 JWT 写入姓名和角色；下游只在内部 Compose 网络监听，Compose 不发布其宿主机端口。`/api/auth/me` 仅用于展示网关注入的身份，直接暴露下游服务会破坏这一信任边界。Docker 主机管理员和同网络容器仍可直接访问服务；生产环境还需使用网络策略、服务间认证、TLS 和密钥管理保护内部通信。

课堂账号仅用于演示；角色并非细粒度资源所有权控制。旧版直接访问 8081–8084 的脚本需改为通过网关，预约服务访问宠物服务仍使用内部 Nacos 服务发现。
