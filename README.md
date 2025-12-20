多数据库同步项目
本项目演示了一个用于教学/实验目的的多数据库（MySQL、Oracle、SQL Server）同步系统。

数据同步
我们在 src/main/java/com/example/database/scheduler/DataSyncScheduler.java 中实现了一个定时同步任务。

行为概要
同步任务周期性运行（默认每 60 秒一次），并按以下顺序将每个数据库作为“源”进行读取：Oracle → SQL Server → MySQL。
MySQL 被视为最终权威数据源，因为它在最后被同步（因此 MySQL 的变更会覆盖之前从其他数据库同步过来的数据）。
对于每个源数据库，调度器会对另外两个目标数据库执行 upsert（插入或更新） 操作。
支持同步的实体包括：Users（用户）、Products（商品）、Inventories（库存）、Orders（订单）、OrderItems（订单项）、Payments（支付）、IdSequence（ID 序列）。
默认情况下，自动删除（清理）功能是禁用的，以避免在同步运行期间因其他数据库独立写入而导致意外删除记录。
配置
清理行为由一个应用配置属性控制：
datasync.cleanup.enabled（布尔值，默认为 false）
false（默认）：跳过清理步骤（即不会删除目标库中存在但源库中不存在的记录）。这是安全的默认设置。
true：启用清理步骤；启用后，调度器会删除目标数据库中那些在源数据库中不存在的记录。
在 application.properties 或 application.yml 中添加该属性并重启应用即可生效。例如（application.properties）：
Properties
编辑
datasync.cleanup.enabled=true
安全提示与建议
默认安全模式（禁用清理）：可防止在多写入源场景下意外删除数据，推荐用于测试或多数据库独立写入的环境。
如果启用清理，请务必谨慎：如果某条记录存在于目标库但不存在于当前源库（例如，在 Oracle 作为源时，有人直接向 MySQL 插入了新记录），该记录将在清理阶段被删除。
在生产环境中，建议采用以下更安全的策略：
基于 updated_at 时间戳进行冲突解决，并仅在源数据更新时间更新且标记为“已删除”时才执行删除。
使用软删除（通过标志位字段）代替物理删除。
维护变更日志（CDC, Change Data Capture）以实现增量且一致的同步。
如果允许多个数据库并发写入，请考虑加锁或协调写入操作。
前端是否需要了解此机制？
不需要。同步完全是后端逻辑，前端在正常情况下无需调用任何同步接口，也无需感知该任务的存在。
但如果你希望提供管理功能，可以考虑增加以下前端支持：
手动触发同步的按钮（立即执行一次同步）
显示上次同步状态、日志，或提供运行时开关来切换 datasync.cleanup.enabled（避免每次修改配置都要重启）
审计仪表盘，展示各数据库之间的变更记录
测试与验证
启动应用：
Bash
编辑
./mvnw spring-boot:run
在某个数据库（如 Oracle）中插入或更新一条记录，等待最多 60 秒，检查其他数据库是否已同步该记录。
如果启用了清理功能，可通过从源数据库删除一条记录，然后观察下一次同步后目标数据库是否也删除了该记录，来验证清理是否生效。
相关文件
src/main/java/com/example/database/scheduler/DataSyncScheduler.java