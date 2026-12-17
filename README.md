# 校园体育赛事管理系统

基于 SpringBoot + Vue3 的校园体育赛事管理系统，面向高校体育管理部门、教练和学生，实现赛事报名、赛程编排、成绩统计、资讯发布等功能。

## 技术栈

### 后端
- **框架**: Spring Boot 3.2.0
- **持久层**: MyBatis-Plus 3.5.5
- **安全**: Spring Security 6 + JWT
- **数据库**: MySQL 8.0
- **文档**: Knife4j (Swagger)
- **工具**: Lombok, Hutool

### 前端
- **框架**: Vue 3.4 + TypeScript
- **UI组件**: Element Plus 2.4
- **构建工具**: Vite 5
- **状态管理**: Pinia
- **图表**: ECharts 5
- **HTTP**: Axios

## 功能模块

### 角色权限（v2.0 职责分离）
- **系统管理员 (`ADMIN`)**：纯系统层与组织治理（用户账号维护、学院维护、任命各院「学院负责人」、平台系统公告、全校统计只读监管），不参与具体赛事业务写操作。
- **赛事组织者 (`EVENT_ADMIN`)**：校体育部竞赛统筹与发布（赛事立项/发布/开赛/完赛、运动项目规则配置与**指派体育项目负责人**、校园公开赛报名审核、**全赛事一键统筹排赛程、对阵编排与发布**、赛事资讯发布、**错误公示成绩撤回兜底**、**校纪录终审核定**）。
- **教师 (`TEACHER`)**：一线业务执行账号（工号登录），按动态指派承担两类职责（不再设独立“裁判”登录角色）：
  - **学院负责人**（系统管理员按学院任命）：各学院教师账号，审核**本学院**学生在学院代表赛中的个人/团队报名并导出本院名单。
  - **项目负责人**（赛事组织者按运动项目指派，**仅限体育学院/体育部教师**）：赛程发布且赛事开赛后直接负责本人项目的**对抗比分录入、项目总成绩录入/导入/汇总/未发布记录删除、本项目成绩发布与撤回**及**校纪录提报**；「赛程查看」对教师保持纯只读，排程中的「执裁裁判」为记录字段，自动排程时由系统从体育学院/体育部教师中均衡分配。
- **学生 (`STUDENT`)**：赛事浏览、个人/团队报名、查看已发布赛程与对阵、查询个人成绩/公示榜单与校纪录。

### 核心功能
1. **赛事管理**: 赛事CRUD、发布/取消、状态管理
2. **运动项目**: 项目配置、分类管理
3. **报名管理**: 在线报名、审核流程
4. **赛程编排**: 赛程安排、场地分配
5. **成绩管理**: 成绩录入、排名计算、Excel导入导出
6. **统计分析**: ECharts可视化、数据报表
7. **资讯发布**: 公告/新闻管理

## 快速开始

### 一键启动（推荐）

已提供 `docker-compose.yml`，会自动启动 MySQL、Spring Boot 后端和 Vue 前端，并导入表结构及演示数据：

```bash
docker compose up -d --build
```

启动后访问：<http://localhost:3000>。默认账号均为 `123456`：`admin`（管理员）、`teacher1`（教练）、`student1`（学生）。

> 说明：
> - 宿主机 3306 端口通常已被本机 MySQL 占用，因此容器内 MySQL 映射到宿主机 **3307**；后端在容器网络内仍通过 `mysql:3306` 访问，无需改配置。
> - 镜像来自 `docker.m.daocloud.io` 镜像站，首次启动需拉取较慢；若遇到 TLS handshake timeout，重试即可。
> - 若数据库初始化失败，执行 `docker compose down -v` 清空数据卷后重新启动。

停止服务：

```bash
docker compose down
```

如需清空数据库并重新导入演示数据，执行 `docker compose down -v` 后再次启动。

### 从原版本升级数据库

本分支新增登录版本、对阵关联赛程和成绩公示字段。已有数据库先备份，然后在
`sports_events` 库执行一次 `docs/04-DB/migrations/001-workflow.sql`，再启动新代码。
现有库随后执行一次 docs/04-DB/migrations/002-demo-sports.sql。
校纪录功能需要 `docs/04-DB/migrations/003-school-records.sql`。该脚本可在现有库重复执行，
演示环境可随后重新执行 `backend/src/main/resources/db/demo_extended.sql`，补充标有「模拟纪录」的记录。
已有库按顺序补齐 `docs/04-DB/migrations/` 下的 004 至 008 迁移，启用学院负责人、按轮发布对阵和项目负责人等功能。各迁移执行一次。
全新的演示库使用 `schema.sql` 和 `data.sql`；这两个初始化脚本会重建或清空相关表。
升级后各账号重新登录。历史成绩保留原有可见性，后续录入或修改项目成绩后需重新公示。
历史对阵可由管理员在对阵编辑弹窗补绑原赛程。管理员在「对阵管理 → 编排与发布」查看缺少赛程、待编及待发布的轮次。历史对阵保留供管理员核对，确认发布后其他角色可在可见赛事的「赛程查看」中打开。
超级管理员在「用户管理 → 全部账号」查看和维护账号，在同页的「学院与负责人」维护学院及当前负责人账号。每个学院可选用一名已启用的本学院教练账号，也可在指定时直接新建教练账号。负责人用工号登录后，在「报名管理」审核本学院学生在已发布赛事中的报名。

启动应用不再重置账号密码。可通过 `JWT_SECRET` 设置至少 32 字节的独立密钥，
未设置时使用进程临时密钥，应用重启后需要重新登录。

### 校园赛事资料更新

页面资料已统一使用自然的赛事、人员、学院、队伍和场地名称。已有旧版数据先备份，再执行 `docs/04-DB/migrations/009-campus-content.sql`；新库直接使用新版初始化脚本。[更新说明与账号](docs/06-Testing/campus-data.md)。登录账号和密码保持不变，学号更新为数字编号；实际业务数据和状态保留。

### 模拟数据与功能演示

仓库包含完整的虚构模拟数据，首次启动空的 Docker 数据卷时自动导入；已有数据卷按各说明中的命令追加导入，无需清空数据库。

| 数据脚本 | 展示场景 | 使用说明 |
| --- | --- | --- |
| `backend/src/main/resources/db/demo_full.sql` | 15场赛事、45个项目、278条报名、30场赛程、19场对阵、149条成绩、10项校纪录、12条资讯 | [完整演示与账号清单](docs/06-Testing/full-demo.md) |
| `backend/src/main/resources/db/demo_functional.sql` | 2场测试赛事、6个项目、6个学生账号、教练录分与改派、报名和公告状态 | [功能测试数据与操作步骤](docs/06-Testing/functional-demo.md) |
| `backend/src/main/resources/db/demo_extended.sql` | 个人、接力、双打、拔河、龙舟及异常赛况 | [扩展模拟数据](docs/06-Testing/extended-demo.md) |

新增模拟账号初始密码均为 `123456`。追加脚本可重复执行，保留已有记录、人工修改和账号密码；已有赛事的日期不会随重复导入刷新。导入要求及数据库迁移顺序见对应说明。

### 扩展模拟数据

backend/src/main/resources/db/demo_extended.sql 为追加式、可重复执行的模拟数据脚本，
包含特色个人项目、接力、双打、拔河、集体跳绳、龙舟及异常赛况。
已有库完成 001、002 迁移后，可单独在对应数据库执行该脚本。赛事使用自然的校园体育活动名称。
原有记录和手工修改会保留；再次导入也会按报名明细校准模拟项目计数。
Docker 全新数据库会顺序导入基础与扩展数据。

新增 demo_s01 至 demo_s24 账号，密码与基础演示账号一致，为 123456；
学号 DEMO001 至 DEMO024。队长填写其他队员学号报名，每队人数含本人。
个人项目的报名上限按人，团队项目按队。团队成绩按报名队伍保存一次，公示后队员均可查看。
次数、持续时间、裁判打分和人工综合积分可以使用计分方式并配置单位及升降序。
未出赛 DNS、未完成 DNF、取消资格 DSQ 单列且不参与排名。
当前系统保留单个项目的最终成绩；多轮分项评分、自动综合折算、替补上场和自动轮空仍需进一步设计。

### 环境要求
- JDK 17+
- Node.js 18+
- MySQL 8.0+
- Maven 3.8+

### 数据库初始化

```sql
-- 创建数据库
CREATE DATABASE IF NOT EXISTS sports_events DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

-- 导入表结构
mysql -u root -p sports_events < docs/04-DB/schema.sql

-- 导入测试数据
mysql -u root -p sports_events < backend/src/main/resources/db/data.sql
```

### 后端启动

```bash
cd backend

# 修改数据库配置 (application.yml)
# spring.datasource.url, username, password

# 编译打包
mvn clean package -DskipTests

# 运行
java -jar target/sports-events-1.0.0.jar

# 或使用Maven直接运行
mvn spring-boot:run
```

后端启动后访问:
- API文档: http://localhost:8080/doc.html
- 健康检查: http://localhost:8080/actuator/health

### 前端启动

```bash
cd frontend

# 安装依赖
npm install

# 开发模式运行
npm run dev

# 生产构建
npm run build
```

前端启动后访问: http://localhost:3000

## 测试账号

| 角色 | 用户名 | 密码 | 职责说明 |
|------|--------|------|------|
| 系统管理员 | admin | 123456 | 用户管理、学院与负责人配置、系统公告、全局统计只读 |
| 赛事组织者 | demo_manager | 123456 | 赛事立项、项目与负责人指派、公开赛审报、赛程与对阵编排发布、成绩撤回兜底、校纪录核定 |
| 教师（学院负责人/项目负责人） | teacher1 / demo_coach01 ~ demo_coach07 | 123456 | 按学院审本院报名；按指派项目录入比分、成绩、发布项目成绩与提报校纪录 |
| 学生 | student1 ~ student5 / demo_u01 ~ demo_u48 | 123456 | 赛事浏览、个人/团队报名、查赛程对阵与公示成绩 |

## 项目结构

```
Sports-Events/
├── backend/                    # 后端项目
│   ├── src/main/java/com/sports/
│   │   ├── common/            # 通用模块
│   │   │   ├── config/        # 配置类
│   │   │   ├── entity/        # 基础实体
│   │   │   ├── exception/     # 异常处理
│   │   │   └── result/        # 统一响应
│   │   ├── modules/           # 业务模块
│   │   │   ├── auth/          # 认证模块
│   │   │   ├── event/         # 赛事模块
│   │   │   ├── sportitem/     # 运动项目
│   │   │   ├── registration/  # 报名模块
│   │   │   ├── schedule/      # 赛程模块
│   │   │   ├── result/        # 成绩模块
│   │   │   ├── news/          # 资讯模块
│   │   │   ├── statistics/    # 统计模块
│   │   │   └── system/        # 系统模块
│   │   └── security/          # 安全模块
│   └── src/main/resources/
│       ├── application.yml    # 应用配置
│       └── db/                # 数据库脚本
├── frontend/                   # 前端项目
│   ├── src/
│   │   ├── api/               # API接口
│   │   ├── layout/            # 布局组件
│   │   ├── router/            # 路由配置
│   │   ├── stores/            # 状态管理
│   │   ├── styles/            # 全局样式
│   │   ├── types/             # 类型定义
│   │   ├── utils/             # 工具函数
│   │   └── views/             # 页面组件
│   └── vite.config.ts         # Vite配置
└── docs/                       # 项目文档
    ├── 00-Index.md            # 文档索引
    ├── 01-Requirements/       # 需求文档
    ├── 02-Architecture/       # 架构设计
    ├── 03-API/                # API文档
    ├── 04-DB/                 # 数据库设计
    ├── 05-Frontend/           # 前端设计
    └── 07-Plan/               # 项目计划
```

## API接口

### 认证接口
- `POST /api/auth/login` - 用户登录
- `POST /api/auth/register` - 用户注册
- `GET /api/auth/info` - 获取用户信息
- `POST /api/auth/logout` - 退出登录

### 赛事接口
- `GET /api/events` - 赛事列表
- `POST /api/events` - 创建赛事
- `GET /api/events/{id}` - 赛事详情
- `PUT /api/events/{id}` - 更新赛事
- `DELETE /api/events/{id}` - 删除赛事
- `POST /api/events/{id}/publish` - 发布赛事

### 报名接口
- `GET /api/registrations` - 报名列表
- `POST /api/registrations` - 提交报名
- `POST /api/registrations/{id}/approve` - 审核通过
- `POST /api/registrations/{id}/reject` - 审核拒绝

### 成绩接口
- `GET /api/results` - 成绩列表
- `POST /api/results` - 录入成绩
- `GET /api/results/export` - 导出成绩（Excel）
- `POST /api/results/import` - 导入成绩（Excel）
- `GET /api/results/template` - 下载成绩导入模板
- `GET /api/results/my/statistics` - 我的成绩统计（参赛次数、金银铜牌）

详细API文档请参考: [docs/03-API/api.md](docs/03-API/api.md)

## 演示流程

> 想直接体验“报名”，请使用 **2026年冬季运动会**（状态：报名中，报名截止 2026-12-04），这是当前日期下唯一开放报名的演示赛事；2024 年的赛事只用于展示历史数据。

### 管理员操作
1. 登录系统 → 创建赛事 → 添加运动项目 → 发布赛事
2. 审核报名 → 编排赛程 → 录入成绩
3. 查看统计报表

### 学生操作
1. 注册/登录 → 浏览赛事 → 选择项目报名
2. 查看报名状态 → 查看赛程安排
3. 查看比赛成绩和排名

### 教练操作
1. 登录系统 → 查看赛程安排
2. 录入/导入比赛成绩
3. 审核学生报名（可选）

## 开发说明

### 代码规范
- 后端遵循阿里巴巴Java开发规范
- 前端遵循Vue3 Composition API风格
- 统一使用UTF-8编码

### 提交规范
- feat: 新功能
- fix: 修复bug
- docs: 文档更新
- style: 代码格式
- refactor: 重构
- test: 测试相关

## 文档

- [产品需求文档](docs/01-Requirements/PRD.md)
- [业务规则](docs/01-Requirements/BusinessRules.md)
- [架构设计](docs/02-Architecture/Architecture.md)
- [API接口文档](docs/03-API/api.md)
- [数据库设计](docs/04-DB/schema.md)
- [前端页面设计](docs/05-Frontend/PagesAndFlows.md)
- [项目计划](docs/07-Plan/Sprints.md)

## License

MIT License

## 项目负责人和新闻公告

赛事组织者在「赛事工作台 → 运动项目 → 指派负责人」中设置「项目负责人」（仅限体育学院或体育部已启用教师）。负责人按运动项目保存，同一项目所有场次共用；一名教师可负责多个项目。清空或更换后，原负责人的成绩与比分权限立即失效。

项目负责人在「成绩管理」中仅能录入、导入、编辑、删除未发布、发布/撤回自己负责项目的成绩及录入对抗比分；Excel 导入逐行校验项目权限。赛事组织者可对已发布成绩进行撤回兜底。原 teacher1、teacher2 账号和密码继续使用，内部 TEACHER 角色代码保留兼容。

系统管理员在「系统公告」中仅可维护无关联赛事的平台系统公告；赛事组织者在「赛事资讯」中仅可维护关联具体赛事的赛事资讯；教练和学生只能查看已到发布时间的已发布内容。

## 全功能演示数据

[demo_full.sql](backend/src/main/resources/db/demo_full.sql) 提供15场赛事、45个项目、58个账号、278条报名、30场赛程、19场对阵、149条成绩、10条模拟校纪录和12条资讯，覆盖全部赛事状态、个人与团队、学院名额、教练负责人、多轮对阵、并列排名及DNS/DNF/DSQ。

全新 Docker 数据卷会在基础和扩展数据之后自动导入。已有库完成001—008迁移并备份后，可单独导入该脚本。演示日期以首次导入日为基准，重复导入保留已有数据和人工修改。

新增账号密码均为 `123456`：`demo_manager`（赛事管理员）、`demo_coach01` 至 `demo_coach07`（教练，其中前六位兼任学院负责人）、`demo_u01` 至 `demo_u48`（学生）。另有停用教练和停用学生各一名，用于验证账号状态。

导入命令、各模块演示路线和完整账号清单见 [全功能演示数据使用说明](docs/06-Testing/full-demo.md)。
