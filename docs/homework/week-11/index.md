# 第 11 周：消息队列

## 设计领域事件

预约提交后发布预约创建事件，由宠物服务异步记录通知。事件格式和交换机、队列、路由键见 [消息设计](../../messaging.md)。

## 集成 RabbitMQ

在 `.env` 中配置 `RABBITMQ_USER`、`RABBITMQ_PASSWORD`，运行 `docker compose up -d --build`。管理界面默认 http://localhost:25672。生产失败记录错误日志。

## 可观察证据

查看管理页面的 `petcare.appointment.notification` 队列；运行 `docker compose logs appointment-service pet-service pet-service-b` 查找 `APPOINTMENT_EVENT_SENT` 与 `APPOINTMENT_EVENT_CONSUMED`。截图保存至 `screenshots/`。

实际验证中，预约 35 的发送和消费日志对应同一预约 ID。队列截图显示两个消费者和 `appointment.created` 绑定。

![队列](screenshots/rabbitmq-queue.png)
![消费者与绑定](screenshots/queue-consumers-bindings.png)
![发送和消费日志](screenshots/event-logs.png)

## 测试

启动服务并确保预约开关开启。在 Git Bash 设置 `DEMO_USER_PASSWORD` 后运行 `bash scripts/message-test.sh`，脚本创建宠物和预约并检查同一预约 ID 的发送、消费日志。脚本会向数据库增加测试记录。

截图中的预约 36 验证通过，日志显示发送及消费成功。

![消息测试结果](screenshots/message-test.png)
