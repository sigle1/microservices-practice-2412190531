# 宠安心微服务拆分设计

## 拆分映射与服务边界

第 04 周单体中的宠物档案与预约模块拆分为三个按业务能力划分的服务，而不是按 Controller、Service、Repository 技术层拆分。`monolith/` 保留为原始单体版本，用于与拆分后的服务对照。

| 单体模块 | 微服务 | 端口 | 职责 | 独立数据库与拥有表 |
| --- | --- | ---: | --- | --- |
| 主人资料（由宠物主人信息演进） | user-service | 8081 | 管理主人基本资料 | `user_db`：`app_users` |
| 宠物档案 | pet-service | 8082 / 8084 | 管理宠物资料，仅保存主人 ID；两个实例共用 pet_db | `pet_db`：`pets` |
| 预约管理 | appointment-service | 8083 | 校验宠物、创建预约、校验重复预约 | `appointment_db`：`appointments` |

每个服务只读写自己数据库中的表：`pets.owner_id` 与 `appointments.pet_id` 都只是跨服务 ID，不建立跨库外键。服务不得直接使用其他服务的 Repository。

## 调用关系

预约创建流程为：客户端请求 appointment-service；预约服务通过 OpenFeign 以服务名 `pet-service` 发起调用，Feign 从 Nacos 的 `PERSONAL_GROUP` 分组取得当前实例，并由 Spring Cloud LoadBalancer 选择一个实例访问 `GET /api/pets/{id}`；宠物存在后才在 `appointment_db` 写入预约。无实例或连接失败返回 503；宠物不存在返回 404；失败时预约服务不会写入本地数据。

```mermaid
flowchart LR
    C[客户端] --> U[user-service :8081]
    C --> P1[pet-service / pet-a :8082]
    C --> P2[pet-service / pet-b :8084]
    C --> A[appointment-service :8083]
    A -- "OpenFeign: pet-service GET /api/pets/{id}" --> N[Nacos :8848 / PERSONAL_GROUP]
    N -. 返回两个实例 .-> L[Spring Cloud LoadBalancer]
    L --> P1
    L --> P2
    U --> UDB[(user_db / app_users)]
    P1 --> PDB[(pet_db / pets)]
    P2 --> PDB
    A --> ADB[(appointment_db / appointments)]
```

第 07 周接入 Nacos 3.2.4，三个服务使用与本设计一致的服务名注册到同一命名空间和 `PERSONAL_GROUP` 分组。第 08 周 appointment-service 改用 OpenFeign 声明式调用，pet-service 运行 `pet-a`、`pet-b` 两个实例，二者注册为同一服务名共享 `pet_db`；Feign 按服务名获取实例，LoadBalancer 实际分发请求，预约响应返回 `petInstanceId` 用于核对。

## 设计结论

用户、宠物和预约分别具有独立的数据生命周期与演进节奏。将宠物校验保留为 HTTP 协作可以避免预约服务读写宠物表，同时让服务不可用、超时和远端资源不存在等失败情况可以被明确处理。该流程仍存在“远端校验成功后、本地写入失败”的窗口；本周仅记录并处理基本失败，不实现分布式事务、补偿或消息机制。
