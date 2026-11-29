# Nacos 配置管理

非敏感业务提示集中保存在 Nacos，默认命名空间 public、分组 `PETCARE_CONFIG`。`CONFIG_ENV` 选择 `dev` 或 `test`；注册发现仍使用 `PERSONAL_GROUP`。

| Data ID | 环境 | 用途 |
| --- | --- | --- |
| `pet-service-dev.properties` | dev | 宠物服务提示 |
| `pet-service-test.properties` | test | 宠物服务提示 |
| `appointment-service-dev.properties` | dev | 预约开关与 Feign 连接和读取超时 |
| `appointment-service-test.properties` | test | 预约开关与测试环境 Feign 超时 |

配置示例在 `config/nacos/`。在 Nacos 控制台配置管理中逐一发布，选择对应 Data ID、Group `PETCARE_CONFIG`、格式 `properties`，内容复制示例文件。容器通过 `CONFIG_ENV` 选择环境，读取与监听 Nacos 的变更；接口返回服务实际读取的值。修改 `.env` 后重新创建容器以切换环境，变更 Nacos 内容本身无需重启。

预约服务之前的 Feign 连接、读取超时已从本地 YAML 移到各环境的 Nacos 配置。`petcare.appointment.enabled` 是动态预约开关，为 `false` 时创建预约返回 503，恢复 `true` 后可继续预约。Feign 超时在客户端创建时应用，不把配置刷新等同于已有客户端立即生效；如需改变超时应重建服务或单独验证客户端刷新机制。

密码、JWT 密钥和数据库凭据仅通过未提交的 `.env` 提供，不写入配置中心或示例。dev/test 通过 Data ID 区分，属于逻辑隔离；生产环境需要单独命名空间、权限隔离及独立凭据。`optional` 导入使配置不存在时使用 `local-default`，看到默认值不代表已加载 Nacos。
