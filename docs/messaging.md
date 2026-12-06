# 预约创建事件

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
