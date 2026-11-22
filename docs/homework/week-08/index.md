# 第 08 周：OpenFeign 与负载均衡

本周在“宠安心”个人微服务项目上，将 appointment-service 调用 pet-service 的方式从手写 `RestTemplate`/`DiscoveryClient` 改为 OpenFeign，并把 pet-service 部署为两个实例，验证 Feign 通过 Nacos 和 Spring Cloud LoadBalancer 完成实际分发。

## 1. 选择一个跨服务业务流程

选择“创建预约前校验宠物”：

```text
客户端
  → appointment-service POST /api/appointments
  → OpenFeign: pet-service GET /api/pets/{id}
  → 宠物存在后写入 appointment_db
```

调用方是 appointment-service，被调用方是 pet-service；接口路径是 `GET /api/pets/{id}`。appointment-service 不直接访问 `pet_db`，只保存 `petId`。

完整链路图、错误边界和设计说明见 [../../service-communication.md](../../service-communication.md)。

实现思路：

- 预约创建必须先查询宠物，属于真实业务依赖；
- OpenFeign 接口 `PetServiceClient` 使用服务名 `pet-service`，不写容器 IP；
- 查询成功后继续原有重复预约校验和本地保存；
- 宠物不存在返回 404；无实例、连接失败或超时返回 503；
- 失败发生在本地保存之前，不会把失败当成成功写入预约。

运行命令：

```bash
docker compose up -d --build
docker compose ps
curl -i -X POST http://localhost:8083/api/appointments \
  -H "Content-Type: application/json" \
  -d '{"petId":1,"appointmentTime":"2027-04-01T10:00:00","reason":"feign"}'
```

实际正常调用返回 201，响应中包含 `petInstanceId`，可核对本次请求由哪个 pet-service 实例处理。

## 2. 使用 OpenFeign

### 依赖

appointment-service 增加：

```xml
<dependency>
  <groupId>org.springframework.cloud</groupId>
  <artifactId>spring-cloud-starter-openfeign</artifactId>
</dependency>
<dependency>
  <groupId>org.springframework.cloud</groupId>
  <artifactId>spring-cloud-starter-loadbalancer</artifactId>
</dependency>
```

启动类：

```java
@SpringBootApplication
@EnableFeignClients
public class AppointmentServiceApplication { }
```

### Feign Client

```java
@FeignClient(name = "pet-service")
public interface PetServiceClient {

    @GetMapping("/api/pets/{id}")
    PetSummary getPet(@PathVariable("id") Long id);

    record PetSummary(Long id, Long ownerId, String name, String species, String instanceId) { }
}
```

调用方不配置 `http://pet-service:8080`，只使用服务名。Feign 从 Nacos 获取 `pet-service` 实例，再由 LoadBalancer 选择实例。

### 调用逻辑

```java
PetServiceClient.PetSummary pet = petClient.requirePet(petId);
if (appointmentRepository.existsByPetIdAndAppointmentTime(petId, appointmentTime)) {
    throw new ResponseStatusException(HttpStatus.CONFLICT, "...");
}
Appointment saved = appointmentRepository.save(new Appointment(...));
return new AppointmentCreated(saved, pet.instanceId());
```

### 失败处理

`PetClient` 将 Feign 异常转换为原业务语义：

```java
catch (FeignException.NotFound exception) {
    throw new ResponseStatusException(HttpStatus.NOT_FOUND, "宠物不存在，不能创建预约");
}
catch (FeignException exception) {
    throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "宠物服务不可用，预约未创建");
}
```

`ApiExceptionHandler` 返回 ProblemDetail JSON，包含明确的 `detail` 信息。

Feign 超时：

```yaml
spring:
  cloud:
    openfeign:
      client:
        config:
          default:
            connectTimeout: 2000
            readTimeout: 3000
```

验证方式：正常创建预约返回 201；宠物不存在返回 404；停止两个 pet-service 实例后创建预约返回 503，且没有新增预约。

## 3. 负载均衡验证

### 多实例配置

`compose.yaml` 中新增两个 pet-service 服务，二者使用相同的 `spring.application.name=pet-service` 和同一个 `pet_db`，但实例标识和宿主机端口不同：

| Compose 服务 | `INSTANCE_ID` | 宿主机端口 | 容器端口 |
| --- | --- | ---: | ---: |
| pet-service | pet-a | 8082 | 8080 |
| pet-service-b | pet-b | 8084 | 8080 |

关键配置：

```yaml
pet-service:
  environment:
    INSTANCE_ID: pet-a
  ports:
    - "8082:8080"

pet-service-b:
  environment:
    INSTANCE_ID: pet-b
  ports:
    - "8084:8080"
```

两个实例注册为同一服务名 `pet-service`，Nacos 中有两条实例记录；appointment-service 只配置服务名，不配置宿主机端口。

### 实例标识

pet-service 的 `GET /api/pets/{id}` 返回：

```json
{
  "id": 2,
  "ownerId": 1,
  "name": "LB-...",
  "species": "猫",
  "instanceId": "pet-a"
}
```

appointment-service 将 `instanceId` 记录到日志，并在创建预约响应中返回 `petInstanceId`。

### 验证结果

`scripts/e2e-test.sh` 连续创建 6 条预约，实际输出：

```text
appointment_1 petInstanceId=pet-a
appointment_2 petInstanceId=pet-b
appointment_3 petInstanceId=pet-a
appointment_4 petInstanceId=pet-b
appointment_5 petInstanceId=pet-a
appointment_6 petInstanceId=pet-b

3 pet-a
3 pet-b
```

两个实例各处理 3 次，证明不是只展示注册列表，而是实际发生了负载均衡分发。

运行：

```bash
bash scripts/e2e-test.sh
```

脚本从仓库根目录执行，检查 Nacos 控制台、user-service、两个 pet 实例和 appointment-service 健康状态，然后创建预约并检查两个实例均被访问。

## 4. 测试

### 单元/服务测试

```bash
cd services/appointment-service && mvn test
cd ../pet-service && mvn test
```

结果：

- appointment-service：6 个测试通过；
- pet-service：1 个测试通过；
- 测试使用 H2，关闭 Nacos 自动注册，模拟 Feign Client；
- 覆盖正常调用、404、503、空实例不写预约等场景。

### 端到端测试

```bash
bash scripts/e2e-test.sh
```

实际退出码为 0，输出包含 `3 pet-a`、`3 pet-b`。

失败验证：

```bash
E2E_DEPENDENCY_DOWN=1 bash scripts/e2e-test.sh
```

该模式会停止两个 pet-service 实例，验证预约接口返回 503，并自动尝试恢复实例。需要宿主机能执行 `docker compose`。

也可以手工验证：

```bash
docker compose stop pet-service pet-service-b
curl -i -X POST http://localhost:8083/api/appointments \
  -H "Content-Type: application/json" \
  -d '{"petId":2,"appointmentTime":"2027-06-01T10:00:00","reason":"dependency-down"}'
docker compose start pet-service pet-service-b
```

预期：

```text
HTTP/1.1 503
```

失败时不会写入本地预约记录。

### 超时说明

Feign 连接超时 2 秒、读取超时 3 秒。如果写请求在远端已经执行但调用方超时，结果可能未知；本项目不自动重试，也不实现补偿或分布式事务。因此只能保证调用方不会把明确的失败当成成功，不能保证跨服务写操作的原子性。

## 5. 截图

| 文件 | 内容 |
| --- | --- |
| `screenshots/01-feign-code.png` | Feign Client、调用逻辑和 `@EnableFeignClients` |
| `screenshots/02-load-balancing.png` | e2e 输出中 `pet-a` 与 `pet-b` 各 3 次 |
| `screenshots/03-dependency-down.png` | 停止两个 pet 实例后的 503 |
| `screenshots/04-tests.png` | appointment-service 测试通过 |

![e2e 负载均衡结果](screenshots/02-load-balancing.png)

![pet-service 不可用返回 503](screenshots/03-dependency-down.png)

> 代码截图和测试结果截图仍需补充；截图不得包含 `.env`、密码或 Nacos Token。

## 6. 结论

appointment-service 已通过 OpenFeign 按服务名调用 pet-service，失败时返回 404/503 且不写入预约；pet-service 以 `pet-a`、`pet-b` 两个实例注册到同一 Nacos 服务名，e2e 验证请求实际分布到两个实例。该实现完成了同步跨服务调用和负载均衡验证，但没有引入网关、重试、熔断或分布式事务。
