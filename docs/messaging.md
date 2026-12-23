# 预约通知与幂等

网关从 JWT 写入 X-User-Name。预约服务以创建者为收件人。旧记录没有创建者，状态变化不发通知。通知服务通过 Compose 内网访问，不对宿主机开放端口。GET /api/notifications 只列自己的消息，PATCH /api/notifications/{id}/read 只修改本人记录。

## 两层去重

POST /api/appointments 可带 Idempotency-Key（1 到 128 位字母、数字、点、下划线、冒号或连字符）。Vue 在一次提交成功前重用同一键，成功后下一次点击使用新键。刷新浏览器会丢失未确认的键。旧客户端不带键时仅执行原时段约束。

BookingGuard 对用户名和请求键计算摘要，Redis SET NX 加 30 秒租约，释放时比较持有者。已提交的相同请求返回同一 ID 和当前状态。参数不同或仍在处理返回 409。MySQL 的 request_hash 唯一约束兜底。网关限流本身依赖 Redis，因此不能承诺 Redis 故障时整条链路可用。

预约和 outbox_events 同事务保存。预约服务每 1.5 秒扫描最多 30 条到期事件，收到发布确认且未退回才写 sent_at。失败按 2、4、8、16、32 秒退避，最长间隔 32 秒。重投使用同一个 eventId。通知服务以 event_id 唯一约束去重，重复投递保留已读状态。事件可能乱序到达，列表按入库顺序展示，最终状态以预约表为准。生产使用还需要归档、告警和异常消息隔离。

交换机为 petcare.inbox，路由键为 appointment.changed，持久队列为 petcare.appointment.inbox。SCHEDULED、CANCELLED、COMPLETED 各自生成独立事件。当前 Compose 已关闭旧宠物服务监听器。

~~~json
{"appointmentId":43,"petId":1,"appointmentTime":"2026-12-30T14:04:07","eventId":"b4e92cd5-e6a7-442f-88c6-9c7601834436","recipient":"student","status":"SCHEDULED"}
~~~

## 复现

在根目录运行 python scripts/inbox-test.py。脚本通过网关登录，选一个已有宠物，新建并取消一条测试预约。检查相同请求重放、改参数、跨账号读取及标记已读。加 --redeliver 时通过 RabbitMQ 管理接口再投递同一事件，并核对两条消费日志与一条通知。加 --outage 时会暂时停止本项目 RabbitMQ，创建预约后在 finally 中恢复，适合独立演示环境。不要中断进程，意外中断可执行 docker compose start rabbitmq。

## 第 11 周历史实现


预约服务在预约事务提交后发布 `AppointmentCreated`，宠物服务作为消费者接收并记录通知。消费者目前只记录通知日志，并不实际发送短信或邮件。

| 项目 | 值 |
|---|---|
| 生产者 | appointment-service |
| 消费者 | pet-service（两个实例竞争消费） |
| Exchange | `petcare.appointments`（direct、持久） |
| Queue | `petcare.appointment.notification`（持久） |
| Routing Key | `appointment.created` |

消息 JSON 示例：

```json
{"appointmentId":42,"petId":7,"appointmentTime":"2030-01-01T10:00:00"}
```

发布失败会记录错误日志，已提交的预约不会回滚；当前没有 outbox、发送确认或死信队列，因此不能保证消息必达。消费者收到消息后记录 `APPOINTMENT_EVENT_CONSUMED`。
