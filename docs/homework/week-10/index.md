# Week 10：配置管理

## 配置中心

宠物服务和预约服务通过 Spring Cloud Alibaba Nacos Config 导入非敏感配置。预约服务已有的 Feign 连接及读取超时从本地 YAML 迁至 Nacos；示例位于 `config/nacos/`。Data ID 和分组见 `docs/configuration.md`。

## 多环境配置

开发与测试环境通过 `CONFIG_ENV=dev` 或 `test` 选择不同 Data ID，共用 `PETCARE_CONFIG` 分组。示例值不同，用于识别当前环境；生产隔离要求见配置说明。

## 动态配置验证

配置发布并启动后，使用 `scripts/config-test.sh` 验证服务读取的值。测试会修改宠物提示、关闭预约业务并验证返回 503，随后恢复原配置；需要 Nacos 管理密码和普通用户登录密码作为环境变量。2026-11-29 本机 dev 环境脚本验证通过：两个服务配置读取成功、提示动态刷新成功、预约开关关闭后返回指定 503；执行后恢复测试前的配置。

## 安全配置

`.env` 被 Git 忽略，`.env.example` 仅包含占位值；数据库密码和签名密钥通过环境变量提供，不存入 Nacos 或仓库。截图时遮住令牌和密码。
