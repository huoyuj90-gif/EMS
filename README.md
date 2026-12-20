# EMS · 设备维修管理系统

面向独立制造工厂的设备全生命周期与维修业务系统：报修、工单、预防性维护、备件领用与维修数据统计。

- 后端：Java 17 + Spring Boot 3.3 + MyBatis-Plus + MySQL 8（模块化单体，单 JAR）
- 前端：Vue 3 + TypeScript + Element Plus + Pinia + Vite
- 部署：Linux 单实例，Nginx 静态资源 + `/api` 反代，`systemd` 托管 jar
- 不引入 Redis / MQ / 微服务

设计文档是唯一事实来源，见 `docs/`：

| 文档 | 内容 |
|---|---|
| `docs/设备维修管理系统-开发文档.md` | 业务规则、角色权限、功能范围、验收清单（AC-01~19） |
| `docs/design/01-系统架构设计.md` | 模块划分、依赖方向、横切设计、部署 |
| `docs/design/02-数据库设计.md` | 表结构、枚举字典、索引、事务边界 |
| `docs/design/03-接口设计.md` | 接口契约与错误语义 |
| `docs/design/04-核心业务模块设计.md` | 状态机、自动派工、设备状态重算、统计 SQL |
| `docs/design/05-页面与交互设计.md` | 路由、页面、操作可见性矩阵、H5 |
| `docs/design/06-开发任务拆分.md` | M0~M5 任务与排期 |
| `docs/design/schema.sql` | 建表脚本（19 张表） |

## 目录结构

```
ems-common        统一响应 / 异常 / 枚举 / JWT / UserContext / 编号生成
ems-system        用户、车间、字典、登录鉴权
ems-equipment     位置、分类、设备台账、二维码、设备状态重算
ems-schedule      值班排班、轮询游标
ems-spare         备件、库存、领用、流水
ems-repair        报修、补充报修、工单、设备锁、自动派工、通知
ems-stat          统计报表（只读，允许跨表 SELECT）
ems-pm            预防性维护（V1.1，V1.0 不启用）
ems-application   启动类、配置、拦截器注册、定时任务（唯一可执行模块）
ems-web           Vue 3 前端（独立 npm 工程）
```

依赖方向（编译期强制，禁止反向）：`ems-common ← 所有`；`ems-system ← 其余业务模块`；`ems-equipment` 不得依赖 `ems-repair`；`ems-repair` 通过接口调用 `ems-schedule`、`ems-spare`。

## 本地启动

### 1. 后端

```bash
# 编译 + 单测
mvn -q clean package

# 运行（dev 默认 db 认证，需先启动 MySQL；无库演示用 EMS_AUTH_MODE=demo）
java -jar ems-application/target/ems-application.jar
# 或
mvn -pl ems-application -am spring-boot:run
```

- 默认端口 `8080`，Swagger UI：`http://127.0.0.1:8080/swagger-ui.html`
- 健康检查：`curl http://127.0.0.1:8080/api/auth/login -d '{"username":"admin","password":"123456"}' -H "Content-Type: application/json"`

### 2. 数据库

本机已装 MySQL 8.4（免安装版，数据目录 `C:\Users\Lenovo\tools\mysql-data`，配置 `C:\Users\Lenovo\tools\mysql-ems.ini`）。**没有注册 Windows 服务**（注册需管理员），按需启停：

```powershell
powershell -ExecutionPolicy Bypass -File scripts/db-start.ps1   # 启动，127.0.0.1:3306
powershell -ExecutionPolicy Bypass -File scripts/db-init.ps1    # 建库（执行 docs/design/schema.sql，19 张表）
powershell -ExecutionPolicy Bypass -File scripts/db-stop.ps1    # 停止
```

连接信息：`root / 123456`（仅本机开发用，生产必须换）。若想开机自启，用管理员 PowerShell 执行：

```powershell
& 'C:\Program Files\MySQL\MySQL Server 8.4\bin\mysqld.exe' --install MySQL84 --defaults-file="C:\Users\Lenovo\tools\mysql-ems.ini"
```

**认证模式**：dev 默认 `db`（查 `sys_user` + BCrypt）。想跳过数据库演示，设 `EMS_AUTH_MODE=demo`，用 `application-dev.yml` 里的 7 个演示账号。

首次以 `db` 模式启动会自动写入幂等种子（`DevSeedRunner`）：3 个车间、7 个账号、1 个厂区 / 2 个车间位置 / 3 条产线、3 个设备分类、12 台设备、8 条业务字典（故障类型 / 备件单位）。完整演示数据（备件、排班、历史工单）属 M4 的 T56。

### 3. 前端

```bash
cd ems-web
npm install
npm run dev     # http://127.0.0.1:5173 ，/api 已代理到 8080
npm run build   # 产物 dist/，生产由 Nginx 托管
```

## 演示账号

密码统一 `123456`（与开发文档 9.1 一致）：

| 账号 | 角色 | 车间 |
|---|---|---|
| admin | 系统管理员 | — |
| equip | 设备管理员 | — |
| tech01 / tech02 | 维修技术员 | 维修班组 |
| op01 | 生产人员 | 一车间 |
| sup01 | 生产人员 + 主管 | 一车间 |
| op02 | 生产人员 | 二车间 |

## 当前进度

| 里程碑 | 状态 | 说明 |
|---|---|---|
| M0 工程骨架 | 已完成 | 9 个 Maven 模块、通用层与单测、JWT 拦截与 `@RequireRole`、前端脚手架、登录与主布局 |
| M1 系统管理与设备台账 | 已完成 | 用户/车间/字典 CRUD、停用账号即时失效、`/api/meta/*`、三级位置树、设备分类、设备台账 + 二维码 + 扫码、设备状态接口；AC-01~03 实测 68/68 通过 |
| M2 报修与工单 | 已完成 | 值班排班 + 轮询游标、扫码报修 + 设备锁、自动派工、工单状态机（派工/转派/接单/取消）、报修单与撤销、站内信落库；AC-04~08 实测 80/80 通过 |
| M3 备件与补充报修 | 已完成 | 备件台账 / 流水 / 领用原子扣减、报完成与确认驳回、缺件与优先级、补充报修与代行；AC-09~15 实测 149/149 通过 |
| M4 报表与部署 | 已完成 | 四组统计接口 + 报表页、三个定时巡检、演示种子（33 张历史工单 / 8 个备件）、Linux 部署物料；AC-16~19 实测 73/73 通过 |

M0 的认证有两种模式：`EMS_AUTH_MODE=demo`（用 `application-dev.yml` 里的演示账号，不查库）与 `db`（查 `sys_user` + BCrypt）。`application-dev.yml` 默认 `db`；生产 profile 强制 `db`，避免绕过数据库鉴权。

## M1 验收

后端与前端都起好后，跑接口验收脚本（pwsh 7，需 `-BaseUrl` 可指向其他环境）：

```powershell
pwsh -NoProfile -File scripts/api-smoke.ps1
# 全量输出逐条 [PASS]/[FAIL]，最后一行汇总，失败时退出码非 0
```

覆盖 AC-01（账号与权限）、AC-02（数据范围）、AC-03（位置树 / 设备台账 / 二维码 / 扫码），外加用户、车间、字典 CRUD 与 `/api/meta/*` 契约，共 68 个断言。脚本自带清理：临时设备、位置、分类、用户、字典项在结束时删除。

M1 前端页面（菜单按角色动态生成，见 `ems-web/src/router/menus.ts`）：

| 路由 | 页面 | 可见角色 |
|---|---|---|
| `/equipment/list`、`/equipment/:id` | 设备列表、设备详情（含二维码） | 全部（数据范围受限） |
| `/equipment/location` | 位置管理（厂区 → 车间 → 产线三级树表） | ADMIN、EQUIP_MANAGER |
| `/equipment/category` | 设备分类 | ADMIN、EQUIP_MANAGER |
| `/system/users` | 用户管理 | ADMIN |
| `/system/depts` | 车间管理 | ADMIN |
| `/system/dicts` | 数据字典 | ADMIN |
| `/profile` | 个人中心 / 修改密码 | 全部 |

设备维护（新增 / 编辑 / 状态流转 / 删除 / 二维码下载）仅对 `EQUIP_MANAGER` 开放，ADMIN 为只读，与《05》§4 的可见性矩阵一致。

## M2 验收

```powershell
pwsh -NoProfile -File scripts/api-smoke-m2.ps1
# 与 M1 脚本一样逐条 [PASS]/[FAIL]；脚本会重置 rp_*、站内信、当日游标并重建本周排班（仅供本地 dev 库）
```

覆盖 AC-04~AC-08 共 80 个断言：

| 验收项 | 关键断言 |
|---|---|
| AC-04 扫码报修 | 提交成功返回 `BX`/`GD` 单号，设备状态转维修中（勾选停机），锁记录与照片落库，缺描述 400 |
| AC-05 设备锁 | 重复报修 409 且带已有工单号；两账号并发只成一张；取消后锁同事务删除、可再次报修 |
| AC-06 自动派工 | 并列轮询依次 3→4→3；负载优先（tech01=2 / tech02=0 时派 tech02）；人工转派不动游标；游标在末位回绕到最小 ID；无排班 → 待派工 + 设备管理员站内信 |
| AC-07 人工调度 | 待派工指派后已派工、转派保持状态并通知新技术员、转给本人 400、技术员派工 403 |
| AC-08 接单与超时 | 本人接单 → 维修中并记 `acceptedAt`；紧急单超 2h 置顶标红且 `overdue=true`，一般单不标红；跨车间数据隔离 |

M2 新增后端接口（前缀 `/api`）：

| 分组 | 接口 |
|---|---|
| 排班 | `GET /schedules?startDate&endDate`、`GET /schedules/today`、`POST /schedules`、`DELETE /schedules/{id}`、`POST /schedules/copy`（EQUIP_MANAGER） |
| 报修 | `POST /repairs`（OPERATOR）、`GET /repairs`、`GET /repairs/my`、`GET /repairs/{id}`、`POST /repairs/{id}/cancel` |
| 工单 | `GET /work-orders`、`GET /work-orders/my`、`GET /work-orders/{id}`、`POST /work-orders/{id}/assign|reassign`（EQUIP_MANAGER）、`/accept`（TECHNICIAN 本人）、`/cancel` |
| 站内信 | `GET /notifications`、`GET /notifications/unread-count`、`POST /notifications/{id}/read`、`POST /notifications/read-all` |
| 上传 | `POST /files/upload`（≤5MB、JPG/PNG，回读 `/uploads/**`） |

M2 前端页面：

| 路由 | 页面 | 可见角色 |
|---|---|---|
| `/workorder/list` | 工单列表：超时行浅红置顶 + ❗/「超时」标签（30 秒本地重算）、筛选、派工/转派/接单/取消 | ADMIN、EQUIP_MANAGER、OPERATOR |
| `/workorder/my` | 我的工单（同一张表，仅本人） | TECHNICIAN |
| `/workorder/:id` | 工单详情：基本信息 / 设备 / 补充说明 / 时间线 + 操作矩阵（派工、转派、接单、取消并选择设备是否恢复） | 按数据范围 |
| `/repair/list` | 报修单列表 + 撤销，可切「我的报修」 | ADMIN、EQUIP_MANAGER、OPERATOR |
| `/schedule` | 排班周视图：上周/本周/下周、单元格增删、批量排班、按周复制、今日高亮 | ADMIN（只读）、EQUIP_MANAGER |
| `/h5/repair?code=…` | 扫码报修（设备卡片 / 已有工单摘要 + 补充报修入口 / 表单 + 照片上传 + 409 引导） | 登录用户（提交需 OPERATOR） |
| `/h5/my` | 我的报修（移动端卡片列表 + 撤销） | 登录用户 |

自动派工口径见《04》第 2 节：当日无值班 → 工单保持 `PENDING` 并给全部设备管理员发站内信；否则在「在手单量最少」的并列集合里按 `sch_dispatch_cursor` 轮询，游标无论是否并列都会推进，人工派工/转派不推进。

演示数据（`DevSeedRunner`）会在启动时补齐「今天起 7 天 tech01 / tech02 值班」，保证首次进入即可复现自动派工。

## M3 验收

```powershell
pwsh -NoProfile -File scripts/api-smoke-m3.ps1
# 149 个断言，逐条 [PASS]/[FAIL]；脚本会清空 sp_*、rp_*、站内信、当日游标并重建本周排班（仅供本地 dev 库）
```

覆盖 AC-09~AC-15：

| 验收项 | 关键断言 |
|---|---|
| AC-09 备件与领用 | 台账 CRUD 与 `PJ-` 自增号、低库存筛选（`stockQty <= safetyStock`）、入库 / 盘点调整（调负被拒且库存不变）、流水 before/after 与中文类型、领用金额 = 数量 × 单价、库存不足 400 且不产生领用记录、有领用记录不可删除、缺件标记与设备管理员通知 |
| AC-10 报完成 | 原因 / 措施 < 5 字、工时 0 / 800、停机单缺恢复时间、恢复时间早于停机开始 / 晚于当前时间均 400；成功后 `WAITING_CONFIRM`、`downtimeMinutes = 恢复时间 − 停机开始`、主管与设备管理员收到通知 |
| AC-11 确认与驳回 | 驳回不填原因 400；驳回 → `IN_PROGRESS` + `reject_count=1` + 技术员收到原因；确认 → `CLOSED`、锁释放、设备 `RUNNING`、报修人通知、`closed_at/confirmed_at`；缺件工单可关闭且保留 `shortage_flag=1`（缺件关闭）；已关闭不可再流转 |
| AC-12 撤销与取消 | 已关闭工单再调用报完成 / 确认返回 400 |
| AC-13 排班 | 非技术员、停用用户、同日重复均 400 |
| AC-14 补充报修 | 不建工单 / 不新增锁 / 原工单 `status` 与 `assigned_at` 不变；主报修人通知与同意（`MERGED`，进入补充说明区 + 日志 `SUPPLEMENT_MERGE`）；自审 403；撤回仅本人；拒绝原因必填；超 4 小时提醒主管与设备管理员（`SUPPLEMENT_TIMEOUT`，只发一次）；主管 / 设备管理员代行 `is_proxy=1` 且文案标注「代行同意」；主报修人停用时同样可代行；待同意期间原单关闭 → `INVALID` + 申请人通知，设备可正常报修；已并入不可撤回 |
| AC-15 状态联动 | 勾选停机 → 维修中、未勾选 → 状态不变但占锁、确认关闭 / 未开工取消 → 运行中；有活动工单时停用 / 报废被拒并带工单号；报废不可恢复、不可报修；停用设备不可报修、不可提交补充报修；扫码可见停用状态 |

M3 新增后端接口（前缀 `/api`）：

| 分组 | 接口 |
|---|---|
| 备件台账 | `GET /parts`、`GET /parts/{id}`、`POST /parts`、`PUT /parts/{id}`、`DELETE /parts/{id}`、`POST /parts/{id}/stock-adjust`、`GET /parts/{id}/logs` |
| 备件领用 | `POST /spare-usages`（TECHNICIAN 本人）、`GET /spare-usages`（按数据范围） |
| 工单动作 | `POST /work-orders/{id}/complete`、`/confirm`、`/reject`、`/shortage`；`PUT /work-orders/{id}/priority`（EQUIP_MANAGER） |
| 补充报修 | `POST /supplements`、`GET /supplements`、`GET /supplements/pending`、`GET /supplements/{id}`、`POST /supplements/{id}/approve|reject|withdraw`、`POST /supplements/timeout-notify`（ADMIN 运维入口） |

M3 前端页面：

| 路由 | 页面 | 可见角色 |
|---|---|---|
| `/spare/parts` | 备件台账：查询 / 低库存筛选、增删改、库存调整（入库 / 盘点）、流水抽屉 | ADMIN（只读）、EQUIP_MANAGER |
| `/spare/usages` | 备件领用记录：按工单、备件、日期区间查询 | 按数据范围 |
| `/spare/logs` | 库存流水：备件下拉 + 全量流水 | ADMIN、EQUIP_MANAGER |
| `/supplement/list` | 补充报修：「待我处理」+ 全部列表、同意 / 拒绝 / 撤回、代行标签 | 按数据范围 |
| `/workorder/:id` | 详情新增：报完成、领用备件、缺件标记、确认关闭、驳回、调整优先级与备件领用区 | 按操作矩阵 |
| `/h5/repair` | 补充报修弹窗（说明 + 照片上传） | 登录用户 |

补充报修代行阈值固定 4 小时（《开发文档》附录 A 口径 10），由 `SupplementTimeoutJob`（`ems-repair`，cron `0 */30 * * * *`，每 30 分钟）巡检一次，`notified_proxy_at` 保证同一单只提醒一次；`POST /supplements/timeout-notify` 可手动触发同一逻辑用于验收与运维核对（仅 ADMIN）。

通知统一在业务事务 `afterCommit` 落库，避免事务回滚产生幽灵通知；前端 `NotificationBell` 每 60 秒轮询未读数，点击按 `refType` 跳转工单详情或补充报修列表。

## M4 验收

```powershell
pwsh -NoProfile -File scripts/api-smoke-m4.ps1
# 73 个断言，逐条 [PASS]/[FAIL]；脚本会清空 sp_*、rp_*、站内信并造 6 张工单（仅供本地 dev 库）
```

覆盖 AC-16~AC-19：

| 验收项 | 关键断言 |
|---|---|
| AC-16 设备锁一致性巡检 | 造「终态工单仍占锁 + 停机单设备状态不符」→ 巡检 `redundantLocks=1 / statusMismatches=1`，锁被删除、设备状态被修正为 `MAINTENANCE`，**工单状态一律不改**；删锁后再巡检 `missingLocks=1` 并补齐（`locked_by` 取 `COALESCE(assignee_id, reporter_id, 1)`）；第三次巡检全 0（幂等）；异常只 `log.warn` 并带 `[lock-check]` 关键字 |
| AC-17 缺件汇总 | 昨日 3 条 `SHORTAGE` 日志去重为 2 张工单；只给设备管理员发**一条** `SHORTAGE_MARKED`（`receiver_id=2`）；同日重复触发 `sent=false`、不再发信 |
| AC-18 统计口径 | 故障：PM / 取消 / 期外单均不计，3 次故障、12 台、故障率 0.25、累计停机 180 分钟、MTTR 1.2h、响应 0.3h、MTBF `(12×744−3)/3=2975.0`；改停机 60→120 后累计 240、MTBF 降为 2974.7；空区间次数 0 且 MTBF/MTTR/响应为 `null`（前端显示「—」）仍返回设备台数；`dimension=CATEGORY|DEPT` 与 `deptId` 过滤正确、空维度行不出现；非法 dimension 400。工作量：李维修 3/3/3、5.0h，赵维修接单 2 / 完成 1 / 0.5h（取消单不计工时）；技术员只见本人、访问 `fault` 403。备件：3 件 / 150.00 元、`shortage_flag=1` 且 CLOSED 的缺件单 1 张 |
| AC-19 部署与契约 | `deploy/` 五个文件齐全、`docs/部署文档.md` 存在；`ems.service` 含 `Restart=always` 与 `prod` profile；Nginx 含 history 回退、`/api` 反代与上传目录；`init-db.sh` 导入 `schema.sql` 并建应用账号；prod 上传目录走 `EMS_UPLOAD_DIR`；OpenAPI 已登记 7 条 M4 路径 |

M4 新增后端接口（前缀 `/api`）：

| 分组 | 接口 | 权限 |
|---|---|---|
| 统计 | `GET /stat/overview`、`GET /stat/fault`、`GET /stat/workload`、`GET /stat/parts` | 前三者 EQUIP_MANAGER / ADMIN；`workload` 另对 TECHNICIAN 开放（强制只看本人） |
| 运维 | `POST /admin/jobs/lock-consistency`、`POST /admin/jobs/shortage-summary` | ADMIN |
| 补充报修 | `POST /supplements/timeout-notify`（原 `proxy-notify` 已更名） | ADMIN |

统计口径（`ems-stat`，纯只读跨表 SQL，走 `JdbcTemplate`，不建实体 / Mapper）：

- 区间统一 `[startDate 00:00, endDate+1 00:00)`，只统计 `status='CLOSED'` 且 `order_type='FAULT'` 的工单。
- 运行时长 `runMinutes = 设备台数 × 区间分钟数 − 累计停机分钟`；MTBF `= runMinutes / 故障次数`，MTTR `= 停机分钟 / 故障次数`，响应时长 `= AVG(accepted_at − created_at)`，故障率 `= 故障次数 / 设备台数`。
- 小时保留 1 位、故障率 2 位；分母为 0 一律返回 `null`（前端统一渲染为「—」），不返回 0 以免误读。
- 工作量按 `assignee_id` 聚合：接单数 / 完成数 / 关闭数 / 驳回数 / 工时，期外与取消单不计完成与工时。
- 备件消耗取 `sp_usage.amount` 汇总，缺件数取 `shortage_flag=1` 且 `CLOSED` 的工单数。
- 分类 / 车间维度用「主表 LEFT JOIN 聚合」，聚合后过滤 `eqCount=0` 的空车间与空分类。

M4 定时任务：

| 任务 | 类 | cron | 行为 |
|---|---|---|---|
| 补充报修超时 | `ems-repair` `job.SupplementTimeoutJob` | `0 */30 * * * *` | 超 4 小时未处理的补充报修发 `SUPPLEMENT_TIMEOUT` 给主管与设备管理员，`notified_proxy_at` 去重 |
| 设备锁一致性 | `ems-application` `job.EquipmentLockConsistencyJob` | `0 10 0 * * *` | 终态占锁 → 删锁；活动单缺锁 → 补锁；设备状态与活动停机单不符 → `EquipmentStatusService.recalc`；只修锁与状态，不改工单 |
| 缺件汇总 | `ems-application` `job.ShortageSummaryJob` | `0 0 9 * * *` | 汇总昨日 `rp_work_order_log.action='SHORTAGE'` 的去重工单，给设备管理员发一条 `SHORTAGE_MARKED`，当日已发则跳过 |

M4 前端页面：

| 路由 | 页面 | 可见角色 |
|---|---|---|
| `/stat/fault` | 统计报表：故障分析 / 人员工作量 / 备件消耗三页签，共用日期区间（默认近 30 天）+ 车间 + 分类筛选，故障页可切维度；汇总卡 + 明细表 + 导出 CSV（带 BOM） | ADMIN、EQUIP_MANAGER（技术员仅工作量） |

演示种子（`DevSeedRunner`，四段式：用户 / 设备 / 字典班组 → 备件 / 历史工单）：

- 备件 8 条 `PJ-0001`~`PJ-0008`，其中伺服驱动器 3 台低于安全库存，便于演示缺件提醒。
- 历史工单 33 张（仅当 `rp_work_order` 为空时生成）：24 张 `CLOSED` 分布在设备 1~8、时间跨度今天 −3 ~ −49 天，4 张 `CANCELLED`，5 张活动单（含停机 / 不停机各态），并写设备锁、停机设备置 `MAINTENANCE`、按 `seq%3==0` 生成领用与出库流水回写库存、缺件单补一条「昨天 14:20」的 `SHORTAGE` 日志。
- 重启后端即可恢复这套演示数据；若需重跑验收脚本后再恢复演示数据，先清空 `rp_*` / `sp_*` / `nt_message` 再重启。

Linux 部署（物料见 `deploy/`，完整步骤与验证清单见 `docs/部署文档.md`）：

```bash
# 服务器上（Ubuntu 22.04 示例）
sudo bash deploy/init-db.sh             # 建库建账号 + 导入 schema.sql + 表数校验
sudo bash deploy/deploy.sh              # 拷 jar 与 dist、装 systemd 与 nginx、健康探测
sudo systemctl status ems; journalctl -u ems -f
```

拓扑：Nginx 80 托管 `/opt/ems/web`（history 回退）+ 反代 `/api` 到 `127.0.0.1:8080`、`/uploads/` 直出 `/data/ems/uploads/`；`ems.service` 以 `ems` 用户跑 `ems-application.jar --spring.profiles.active=prod`，配置走 `/etc/ems/ems.env`（`EMS_DB_*` / `EMS_JWT_SECRET` / `EMS_UPLOAD_DIR`），`Restart=always` + journald 日志。

### 演示脚本（约 8 分钟，全部为已实测路径）

1. **登录与首页**：`admin / 123456` → 工作台可见设备总数、今日待处理、低库存备件等指标卡。
2. **报表三个页签**（`/stat/fault`）：默认近 30 天 → 故障分析 6 张卡（故障次数 / 设备台数 / 故障率 / 累计停机 / MTBF / MTTR）与明细表；把维度切到「按车间」，D09 等空车间不会出现；把区间改成本月之前（无数据）→ 全为「—」并出现空态提示；点「导出 CSV」得到带 BOM 的表格。
3. **人员工作量**：切页签 → 李维修 / 赵维修的接单、完成、关闭、工时；用 `tech01` 登录后该页只显示本人一行，直接请求 `/api/stat/fault` 返回 403。
4. **备件消耗**：切页签 → 消耗数量 / 金额 / 缺件工单数；行内可见 `POW-0008 伺服驱动器`（金额最高的那条）。
5. **定时巡检**（ADMIN 手动触发等价于 cron）：`POST /api/admin/jobs/lock-consistency` 返回 `redundantLocks / missingLocks / statusMismatches`，反复调用最终全 0；`POST /api/admin/jobs/shortage-summary` 首调用 `sent=true` 且设备管理员收到一条 `SHORTAGE_MARKED`，同日再调用 `sent=false`。
6. **补充报修超时**：`POST /api/supplements/timeout-notify` → 超 4 小时的待处理补充报修给主管与设备管理员各发一条 `SUPPLEMENT_TIMEOUT`，`notified_proxy_at` 回写后再调用不再重复。
7. **部署校验**：`deploy/` 五个文件 + `docs/部署文档.md`，按文档 8 项验证清单逐条核对（`systemctl status ems`、`curl /api/meta/enums`、上传目录可写、三个 cron 生效等）。

> 演示前若刚跑过验收脚本，先清空 `rp_*` / `sp_*` / `nt_message` 并重启后端，恢复 33 张历史工单与 8 个备件的演示数据。
