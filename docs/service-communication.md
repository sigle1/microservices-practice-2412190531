# 服务间同步调用设计

## 选择流程：创建预约前校验宠物

本项目选择“创建预约前校验宠物”作为必须跨服务完成的流程。预约服务不拥有宠物表，不能直接读取 `pet_db`；它必须先通过 HTTP 向 pet-service 查询宠物，确认宠物存在后才写入自己的预约数据。

```mermaid
sequenceDiagram
    participant C as 客户端
    participant A as appointment-service
    participant N as Nacos
    participant L as Spring Cloud LoadBalancer
    participant P as pet-service（pet-a / pet-b）
    participant DB as appointment_db

    C->>A: POST /api/appointments
    A->>N: 按服务名 pet-service 获取实例
    N-->>A: 两个健康实例
    A->>L: OpenFeign 请求负载均衡
    L->>P: GET /api/pets/{id}
    P-->>A: 宠物信息 + 实例标识
    alt 宠物存在且服务正常
        A->>DB: 保存 appointment
        A-->>C: 201 + appointmentId + petInstanceId
    else 宠物不存在
        A-->>C: 404，不保存
    else pet-service 不可用
        A-->>C: 503，不保存
    end
```

## 调用方、被调用方和接口

| 项目 | 内容 |
| --- | --- |
| 调用方 | appointment-service |
| 被调用方 | pet-service |
| Feign Client | `com.zjgsu.chr.appointment.client.PetServiceClient` |
| 调用的业务接口 | `GET /api/pets/{id}` |
| 服务名 | `pet-service` |
| 注册中心 | Nacos，命名空间 `public`，分组 `PERSONAL_GROUP` |
| 目标实例 | `pet-a`（宿主机 8082）和 `pet-b`（宿主机 8084） |
| 返回处理 | 正常 201；宠物不存在 404；依赖不可用 503 |

## Feign 声明

```java
@FeignClient(name = "pet-service")
public interface PetServiceClient {

    @GetMapping("/api/pets/{id}")
    PetSummary getPet(@PathVariable("id") Long id);

    record PetSummary(Long id, Long ownerId, String name, String species, String instanceId) { }
}
```

调用方不写容器 IP，只写 `pet-service`。Feign 通过 Nacos Discovery 获取实例，再由 Spring Cloud LoadBalancer 选中一个实例。

## 失败边界

`PetClient` 对 Feign 异常做统一转换：

```java
try {
    PetServiceClient.PetSummary pet = petServiceClient.getPet(petId);
    return pet;
} catch (FeignException.NotFound exception) {
    throw new ResponseStatusException(HttpStatus.NOT_FOUND, "宠物不存在...");
} catch (FeignException exception) {
    throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "宠物服务不可用...");
}
```

- 远端 404：保留为业务 404，不创建预约。
- 连接失败、无实例、超时、远端 5xx：返回 503，不创建预约。
- 调用失败在本地 `appointmentRepository.save(...)` 之前发生，因此不会把失败当成成功。
- 写请求超时只代表“结果未知”，不保证远端一定没有执行；本项目不实现自动重试、补偿或分布式事务。

## 多实例与可观察性

pet-service 的两个实例使用相同的 `spring.application.name=pet-service`，但有不同的 `INSTANCE_ID` 和宿主机端口：

```text
pet-service   INSTANCE_ID=pet-a  8082 -> 容器 8080
pet-service-b INSTANCE_ID=pet-b  8084 -> 容器 8080
```

`GET /api/pets/{id}` 的响应增加实例标识：

```json
{
  "id": 1,
  "ownerId": 1,
  "name": "团团",
  "species": "猫",
  "instanceId": "pet-a"
}
```

appointment-service 将该值记录到日志，并在预约响应中返回 `petInstanceId`。`scripts/e2e-test.sh` 连续创建多条预约，检查响应中出现 `pet-a` 和 `pet-b`，从而证明请求实际分发到了两个实例，而不是只看 Nacos 注册列表。
