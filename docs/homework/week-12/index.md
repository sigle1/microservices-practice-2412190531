# 第 12 周：宠物服务多实例扩容

## 扩容方案

选择 `pet-service`：通过网关 `POST /api/pets` 创建宠物，`GET /api/pets/{id}` 查询。网关通过 `lb://pet-service` 从 Nacos `PERSONAL_GROUP` 发现实例；`pet-service`（pet-a）和 `pet-service-b`（pet-b）均连接同一 `pet-db` 中的 `pet_db`。单实例运行 pet-a，双实例增加 pet-b，缩容停止 pet-b。应用实例共享数据库才能看到同一记录；实例数增加后每个实例都有自己的连接池，数据库连接总数可能增加。

## 多实例配置

`compose.yaml` 中两个服务各自设置唯一 `INSTANCE_ID`，不暴露冲突的宿主机端口，共用 `MYSQL_URL=jdbc:mysql://pet-db:3306/pet_db`。网关 `services/gateway-service/src/main/resources/application.yml` 使用 `lb://pet-service`，依赖 Nacos discovery 和 Spring Cloud LoadBalancer。通过 `docker compose up -d --no-build pet-service-b` 启动第二个实例，`docker compose stop pet-service-b` 停止第二实例；这是两个显式配置的服务实例，而非对同一 Compose 服务使用 `--scale`。`docker compose up` 整体启动时仍会启动两者。

[Compose 配置](screenshots/01-compose-pet-config.png) · [两个容器运行状态](screenshots/02-compose-two-instances.png) · [Nacos 健康实例](screenshots/03-nacos-healthy-instances.png)

执行 `docker compose ps pet-service pet-service-b` 查看容器状态。控制台截图当时显示 .7 和 .6，后续脚本运行时为 .7 和 .9。容器地址可能改变，业务响应使用 instanceId 识别实例。

## 扩容验证

在项目根目录 Git Bash 中运行 `bash scripts/scaling-test.sh`。需要先在 `.env` 配置数据库、Nacos 和演示账号；脚本读取该文件且不输出密码或 Token。脚本运行前需先构建最新镜像（`docker compose build`），会创建测试宠物、不清空数据，并在每次读测试宠物前删除对应 Redis 缓存，避免缓存命中掩盖数据库读取。运行结束留下 pet-a；失败时尽力启动 pet-a。启动、注册与发现最长等待 150 秒，刷新期间请求可能失败或超时并重试；写入超时重试可能产生额外测试记录。

2026-12-13 实测：原容器 ID `212066f58cb1740914fa198e1d3b8f48b0506e660ed44d336fda07e0ef4fc3da`。基线记录 ID **20**，主人 ID 1，名字 `scale-6a3562b3-before`，种类 `cat`。双实例 `172.21.0.7:8080`（pet-a）和 `172.21.0.9:8080`（pet-b）均健康注册，同一记录分别由 pet-a 和 pet-b 返回；两个实例日志都有 `PET_CACHE_MISS id=20`。

停止 pet-a 后，Nacos 剩余 pet-b；网关读取 ID 20 仍成功，并通过 pet-b 创建并读回 ID **21**，名字 `scale-6a3562b3-after`、主人 ID 1、种类 cat。恢复 pet-a、停止 pet-b 后，经网关读取 ID 20 和 21 均由 pet-a 返回，关键字段一致。最终脚本输出 `PASS: scaling experiment completed`。

[脚本输出细节](screenshots/04-scaling-test-detail.png) · [完整验证结果](screenshots/05-scaling-test-full.png)

脚本以 http://localhost:8080 为默认业务入口。先停止 B，启动网关及其依赖，再停止 B 确保单实例。创建基线后启动 B，轮询网关直到两个实例都返回同一条记录。执行 `docker compose stop pet-service` 后验证 B 的读写，再执行 `docker compose start pet-service` 等待双实例恢复，最后执行 `docker compose stop pet-service-b`。注册检查和停机后重试间隔为 2 秒，双实例轮询间隔为 0.5 秒，各轮上限 150 秒。

用以下命令复核两个实例的缓存未命中日志，摘录时间为 UTC。

```powershell
docker compose logs --no-color pet-service pet-service-b | Select-String 'PET_CACHE_MISS id=(20|21)\b'
```

```text
08:13:32.502 pet-service-1   PET_CACHE_MISS id=20
08:13:33.844 pet-service-b-1 PET_CACHE_MISS id=20
08:13:45.850 pet-service-b-1 PET_CACHE_MISS id=20
08:14:00.695 pet-service-b-1 PET_CACHE_MISS id=21
08:14:16.745 pet-service-1   PET_CACHE_MISS id=20
08:14:17.207 pet-service-1   PET_CACHE_MISS id=21
```

## 复盘说明

网关返回 `instanceId` 区分实例；测试逐次清理记录缓存且两个实例出现缓存未命中日志，表明新增实例能够从共享数据库获取原有记录。停掉一个实例后需剩余实例、Nacos 注册、网关发现和数据库均正常；发现刷新存在短暂延迟，不保证零中断。数据库是共享依赖，如果数据库不可用或连接数、处理能力已达瓶颈，单独增加应用实例不能解决问题。首次实验发现网关原路由固定到 `http://pet-service:8080`，已改为服务发现；首次停机读回也出现超时，脚本加入了有上限的重试。
