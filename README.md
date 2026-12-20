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
| M2 报修与工单 | 待启动 | AC-04~08 |
| M3 备件与补充报修 | 待启动 | AC-09~15 |
| M4 报表与部署 | 待启动 | AC-16~19 |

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
