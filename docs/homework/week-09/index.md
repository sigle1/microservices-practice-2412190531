# Week 09：网关与 JWT

## API Gateway

`services/gateway-service` 使用 Spring Cloud Gateway；四条路由按 Compose 服务名转发认证、用户、宠物、预约请求，`/actuator/health` 提供网关健康检查。根目录执行 `docker compose up -d --build`，然后访问 `http://localhost:8080/actuator/health`。

2026-11-22 本地验证：健康检查 200；查询不存在的用户和宠物均由对应服务返回 404；缺少必填字段的预约请求返回 400，证明请求到达预约服务。
使用管理员令牌经网关创建用户和宠物后，创建预约返回 201、`SCHEDULED`，并由宠物实例 `pet-a` 完成校验。

## 认证服务

用户服务的 `POST /api/auth/login` 用 BCrypt 验证密码并签发含 `USER` 或 `ADMIN` 角色、有效期一小时的 JWT。首次启动的演示密码通过 `.env` 的 `DEMO_USER_PASSWORD` 和 `DEMO_ADMIN_PASSWORD` 提供，具体账号见根目录 README；密码哈希存入用户数据库。不要上传 `.env`、密码或 JWT。

本地验证两个账号均可登录，数据库中密码哈希前缀为 BCrypt 的 `$2a$`。

## 网关鉴权

网关对受保护接口验签并校验过期时间和签发方；`GET /api/users/admin-check` 和 `POST /api/users` 仅管理员可用。伪造身份头被清除并替换成可信令牌中的身份。详细规则见 `docs/security.md`。

本地验证：无令牌与无效令牌均为 401，普通用户请求管理接口为 403，管理员为 200；普通用户伪造管理员身份头后仍为 403。

## 测试脚本

在 Bash 环境按 README 设置演示账号密码环境变量后运行 `bash scripts/auth-test.sh`。脚本验证无令牌 401、登录和受保护接口 200、伪造身份头被覆盖、普通用户访问管理接口 403、管理员访问 200 及无效令牌 401；失败返回非零退出码。截图应包含实际请求地址及状态码，遮住密码和令牌；保存到 `docs/homework/week-09/screenshots/` 后再上传作业系统。

2026-11-22 本机执行脚本：全部检查通过，退出码为 0。
