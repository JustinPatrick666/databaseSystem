多数据库同步项目
=================

简介
--
本项目是一个用于教学/实验目的的多数据库同步演示系统。它演示了如何在同一应用中同时连接并保持三种不同数据库（MySQL、Oracle、SQL Server）之间的数据一致性。项目包含：实体定义、JPA 仓库、多数据源配置、定时同步调度器、审计事件缓冲与冲突告警（邮件）等。

主要特性
--
- 支持三种数据库：MySQL、Oracle、SQL Server（可在 application.properties 中配置连接信息）。
- 周期性自动同步（默认每 60 秒一次），按时间戳合并各源数据，选择最新修改的记录作为权威并向其他数据库 upsert（插入或更新）。
- 冲突检测：当三端数据在一次同步窗口内互不相同（更严格的三方冲突判定），系统会发送邮件通知管理员并在内存审计缓冲中记录事件。
- 可配置的清理（cleanup）策略：默认禁用物理删除（避免误删），支持运行时切换。
- 具备手动触发同步、查看最近审计事件、开关 cleanup 的能力（服务端提供方法/接口，详见下文）。

架构与代码位置
--
- 主程序：src/main/java/com/example/database/DatabaseApplication.java
- 实体（Entity）：src/main/java/com/example/database/entity/
- JPA 仓库（Repository）：src/main/java/com/example/database/repository/{mysql,oracle,sqlserver}/
- 同步调度器：src/main/java/com/example/database/scheduler/DataSyncScheduler.java
- 邮件服务：src/main/java/com/example/database/service/EmailService.java
- 配置文件：src/main/resources/application.properties

核心设计说明
--
1. 时间基准与冲突解决
   - 不同数据库可能返回不同的时区/时间值。系统统一把时间比较基准设置为北京时间（Asia/Shanghai），并在调度器中将各记录的时间转换为同一时区之后再比较，避免时区导致的误判。
   - 合并策略：对于每条主键相同的记录，系统会挑选三个源（MySQL/Oracle/SqlServer）中 updated_at/last_updated（或 paid_at/createAt）的最新时间对应的记录作为“chosen/latest”，然后把该记录 upsert 到其他两个数据库。
   - 冲突报警：当三源在同一同步窗口内互不相同（即三方值两两不相等）时，系统会发送冲突邮件并把差异写入内存审计缓冲以供查询。

2. 清理（删除）策略
   - 默认 datasync.cleanup.enabled=false：禁止清理（不会在目标库删除那些在源库不存在的记录），以减少多写入场景下误删风险。
   - 启用清理后（true），调度器会删除目标数据库中不在源库集合内的记录（谨慎使用）。

配置说明（重要）
--
在 src/main/resources/application.properties 中配置三条数据源和同步相关项。关键属性示例：

- 多数据源基础（示例）
  spring.datasource.mysql.url=jdbc:mysql://localhost:3306/practice?serverTimezone=Asia/Shanghai&useSSL=false&createDatabaseIfNotExist=true
  spring.datasource.mysql.username=root
  spring.datasource.mysql.password=secret

  spring.datasource.oracle.url=jdbc:oracle:thin:@localhost:1521:orcl
  spring.datasource.oracle.username=PRACTICE_USER
  spring.datasource.oracle.password=secret

  spring.datasource.sqlserver.url=jdbc:sqlserver://localhost:1433;databaseName=practice;encrypt=true;trustServerCertificate=true
  spring.datasource.sqlserver.username=sa
  spring.datasource.sqlserver.password=secret

- 同步与清理
  datasync.cleanup.enabled=false

- 冲突告警邮件（默认接收地址在代码里，或通过配置覆盖）
  datasync.conflict.notify=your-admin@example.com

- 注意：多数据源在项目中通过 @ConfigurationProperties 与 Java 配置类注册，application.properties 中使用各自前缀进行绑定（请参阅代码中的 MultiDataSourceConfig）。

运行与测试
--
1. 构建并启动
   在项目根目录下运行：

```bash
./mvnw -DskipTests package
./mvnw spring-boot:run
```

2. 验证同步
   - 向任一数据库的表（例如 users）插入或更新一条记录，等待调度器触发（默认 60s），检查其他两个数据库是否已被 upsert。
   - 注意观察日志（控制台），调度器会记录每次同步的开始/完成、超时与错误信息，并把审计事件缓存在内存中。

可用的后端控制/监控操作（接口/方法说明）
--
说明：有些操作通过服务类方法暴露（例如 DataSyncScheduler.triggerSyncNow()、getLastRunStatus()、listAllRecentEvents() 等）；如果你需要 HTTP 接口，我可以帮你把这些方法暴露为 REST API（Controller）。

- 手动触发同步
  - 方法：DataSyncScheduler.triggerSyncNow()
  - 说明：立即异步触发一次同步。常用于前端“立即同步”按钮。

- 查看同步状态
  - 方法：DataSyncScheduler.getLastRunAt() / getLastRunStatus()
  - 说明：返回上次触发时间与状态（RUNNING / SUCCEEDED / FAILED...）。

- 获取审计事件（内存缓冲）
  - 方法：DataSyncScheduler.listAllRecentEvents() 或 getRecentEvents(page,size)
  - 说明：返回最近若干条同步/冲突事件，便于在前端展示审计仪表盘。

- 切换 cleanup（运行时）
  - 方法：DataSyncScheduler.setCleanupEnabled(boolean)
  - 说明：可以在运行时启用/禁用清理行为，无需重启（方法会记录该操作事件）。

冲突邮件（告警）
--
当检测到三方数据在同一同步周期内互不相同且满足触发条件时，系统会通过 EmailService 发送邮件至 datasync.conflict.notify 配置的地址。邮件配置（SMTP）需在 application.properties 中配置相应的发送邮箱、主机、端口与授权码（或凭证）。

常见问题与排查建议
--
- 启动报错找不到 DataSourceProperties 等类：请确认使用的 Spring Boot 版本与项目 pom.xml 中依赖一致；如果手动注册 DataSource，请使用 @ConfigurationProperties(prefix = "spring.datasource.<name>") 并在配置类中创建 DataSource 实例。
- 时区问题：已将 MySQL JDBC URL 设置为 serverTimezone=Asia/Shanghai，并在调度器中统一以 Asia/Shanghai 为时区基准进行比较。也建议在 JVM 启动参数中加入 -Duser.timezone=Asia/Shanghai 以彻底统一时区行为。
- Oracle/SQLServer 同步超时或连接问题：检查网络、驱动版本与连接字符串；调度器上有保存超时（默认 15s），长事务或慢连接可能导致超时失败日志。
- 序列/自增 id（IdSequence）同步异常：IdSequence 在各库中使用不同的策略；目前调度器以最大 nextVal 为最终值，并上游下行进行同步，请确认各库表结构与主键定义一致且可写。

后续改进方向（建议）
--
- 暴露 REST 管理接口（Controller）以便前端调用：触发同步、查看状态、拉取审计日志、切换 cleanup 等。
- 增加持久化的审计表（避免进程重启丢失事件）并提供分页查询 API。
- 支持基于变更日志（CDC）或 binlog 的增量同步以提高效率并避免全表扫描。
- 更细致的冲突解决策略（可人工确认/回滚/半自动合并），并把冲突历史持久化。
- 更完善的单元/集成测试（模拟三库并发修改场景）以验证冲突与合并逻辑。

联系我们
--
如需我把 DataSyncScheduler 的管理方法暴露为 REST API（并提供 Postman 示例），或想把 README 改为英文版、加入更多示例，请告诉我，我会继续实现并提交对应代码/文档。
