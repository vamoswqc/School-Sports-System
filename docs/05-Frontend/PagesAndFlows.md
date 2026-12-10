# 前端页面与交互流程文档

> 校园体育赛事管理系统 - 页面设计与交互规范

**文档版本**：v2.0.0（四权分离与双轨审核重构）  
**更新日期**：2026-12-10  
**文档状态**：✅ 已评审  
**负责人**：项目研发组

---

## 1. 页面清单

### 1.1 公共页面

| 页面 | 路由 | 说明 |
|------|------|------|
| 登录页 | /login | 用户登录 |
| 404页 | /404 | 页面不存在 |

### 1.2 系统管理员端页面（`ADMIN`）

| 模块 | 页面 | 路由 | 说明 |
|------|------|------|------|
| 首页 | 赛事总览 | `/dashboard` | 全局监管指标、赛事状态分布与系统快捷入口 |
| 赛事总览 | 赛事列表/详情 | `/events`、`/events/:id` | **只读监管视图**，无增删改与发布按钮 |
| 系统公告 | 公告列表 | `/news` | 仅管理平台级系统公告（不关联具体赛事）；赛事资讯只读 |
| 用户管理 | 账号与学院负责人 | `/users` | 用户账号 CRUD、启停、重置密码；维护学院并任命「学院负责人」 |
| 统计分析 | 全局统计 | `/statistics` | 全校只读数据可视化分析 |
| 个人中心 | 个人信息与密码 | `/profile` | 修改个人资料与密码 |

### 1.3 赛事组织者端页面（`EVENT_ADMIN`）

| 模块 | 页面 | 路由 | 说明 |
|------|------|------|------|
| 首页 | 赛事总览 | `/dashboard` | 全局运营指标与赛事快捷入口 |
| 赛事管理 | 赛事列表/详情 | `/events`、`/events/:id` | 赛事立项、编辑、发布、开赛、结束、取消 |
| | 赛事项目安排 | `/sport-items` | 配置项目规则并**直接指派/改派项目裁判（教师）** |
| 报名管理 | 双轨报名管理 | `/registrations` | 审核**校园公开赛**报名；**只读查看**学院代表赛各院审核进度并导出名单 |
| 赛程查看 | 赛程督导 | `/schedules` | 全校赛程只读督导视角（可跳转至赛事项目安排指派裁判） |
| 对阵进度 | 对阵督导 | `/matches` | 全校对抗项目轮次与比分只读督导 |
| 成绩公示 | 成绩公示与校纪录 | `/results`、`/results/school-records` | 复核项目裁判提交的成绩、预览榜单并**正式公示/撤回**、删除异常记录、**核定/退回校纪录** |
| 赛事资讯 | 新闻与通知 | `/news` | 管理全部赛事新闻、通知与公告 |
| 统计分析 | 全局运营统计 | `/statistics` | 全校赛事、报名、参与度与成绩分布分析 |

### 1.4 教师端页面（`TEACHER`，含动态身份徽章）

顶部导航栏实时展示当前教师动态身份徽章（如 `XX学院负责人`、`项目裁判 (N)`）：

| 模块 | 页面 | 路由 | 可见条件与操作说明 |
|------|------|------|------|
| 首页 | 赛事总览 | `/dashboard` | 仅统计可见赛事、本院学院赛报名、本人负责项目成绩 |
| 赛事查看 | 赛事列表/详情 | `/events`、`/events/:id` | 只读查看可见赛事与各项目裁判指派情况 |
| 本院报名审核 | 报名审核 | `/registrations` | **仅学院负责人可见**：审核本学院在**学院代表赛**中的个人/团队报名并导出本院名单 |
| 赛程安排 / 查看 | 赛程工作台 | `/schedules` | **项目裁判**进入编排工作台，安排本人负责项目的场次、控制**开始/完成比赛**；非裁判教师仅只读查看 |
| 对阵管理 | 编排与比分 | `/matches` | **仅项目裁判可见**：本人负责对抗项目的整轮抽签、手动编排、**按轮发布/撤回**与**临场比分录入** |
| 成绩管理 | 成绩录入与校纪录提报 | `/results`、`/results/school-records` | **项目裁判**录入、编辑、Excel 导入本人负责项目成绩，并为合格成绩**提报校纪录**（无公示与核定权） |
| 新闻公告 | 公告查看 | `/news` | 只读查看已发布公告 |
| 统计分析 | 负责项目统计 | `/statistics` | 仅统计本人负责项目对应的赛事数据 |

### 1.5 学生端页面（`STUDENT`）

| 模块 | 页面 | 路由 | 说明 |
|------|------|------|------|
| 首页 | 赛事总览 | `/dashboard` | 个人报名数、待审数、赛事状态与快捷跳转 |
| 赛事浏览 | 赛事列表/详情 | `/events`、`/events/:id` | 浏览热门项目与已发布赛事、发起个人/团队报名 |
| 我的报名 | 报名记录 | `/my-registrations` | 查看个人/团队报名状态与审核意见，待审可取消 |
| 赛程查看 | 赛程与对阵 | `/schedules` | 查看已发布场次与已发布对阵表，支持快捷跳转公示成绩 |
| 成绩查询 | 成绩与校纪录 | `/result-query` | 含「我的成绩」「公示成绩」「校纪录」三页签 |
| 新闻公告 | 公告列表 | `/news` | 查看已发布公告与赛事通知 |
| 个人中心 | 个人信息与密码 | `/profile` | 维护学号、班级、性别与密码 |

---

## 2. 路由配置

### 2.1 路由结构

```javascript
const routes = [
  // 公共路由
  { path: '/login', component: Login, meta: { public: true } },
  { path: '/404', component: NotFound },
  
  // 主布局
  {
    path: '/',
    component: Layout,
    redirect: '/dashboard',
    children: [
      // 首页
      { path: 'dashboard', component: Dashboard, meta: { title: '首页' } },
      { path: 'home', component: Home, meta: { title: '赛事大厅', roles: ['STUDENT'] } },
      
      // 赛事管理
      { path: 'event', component: EventList, meta: { title: '赛事管理' } },
      { path: 'event/:id', component: EventDetail, meta: { title: '赛事详情' } },
      
      // 项目管理
      { path: 'sport-item', component: SportItemList, meta: { title: '项目管理', roles: ['ADMIN'] } },
      
      // 报名管理
      { path: 'registration', component: RegistrationList, meta: { title: '报名管理', roles: ['ADMIN', 'TEACHER'] } },
      { path: 'my/registration', component: MyRegistration, meta: { title: '我的报名', roles: ['STUDENT'] } },
      
      // 赛程管理
      { path: 'schedule', component: ScheduleList, meta: { title: '赛程管理' } },
      
      // 成绩管理
      { path: 'result', component: ResultList, meta: { title: '成绩管理' } },
      { path: 'result/ranking', component: ResultRanking, meta: { title: '成绩排名' } },
      { path: 'my/result', component: MyResult, meta: { title: '我的成绩', roles: ['STUDENT'] } },
      
      // 公告管理
      { path: 'news', component: NewsList, meta: { title: '公告管理' } },
      { path: 'news/:id', component: NewsDetail, meta: { title: '公告详情' } },
      
      // 系统管理
      { path: 'system/user', component: UserList, meta: { title: '用户管理', roles: ['ADMIN'] } },
      { path: 'system/dict', component: DictList, meta: { title: '字典管理', roles: ['ADMIN'] } },
      
      // 个人中心
      { path: 'profile', component: Profile, meta: { title: '个人信息' } },
      { path: 'password', component: Password, meta: { title: '修改密码' } },
    ]
  },
  
  // 404
  { path: '/:pathMatch(.*)*', redirect: '/404' }
]
```

### 2.2 菜单配置

#### ADMIN 菜单
```javascript
const adminMenus = [
  { path: '/dashboard', title: '首页', icon: 'Dashboard' },
  { 
    path: '/event-manage', 
    title: '赛事管理', 
    icon: 'Trophy',
    children: [
      { path: '/event', title: '赛事列表' },
      { path: '/sport-item', title: '项目管理' },
      { path: '/schedule', title: '赛程管理' },
    ]
  },
  { path: '/registration', title: '报名管理', icon: 'Document' },
  { 
    path: '/result-manage', 
    title: '成绩管理', 
    icon: 'Medal',
    children: [
      { path: '/result', title: '成绩录入' },
      { path: '/result/ranking', title: '成绩排名' },
    ]
  },
  { path: '/news', title: '公告管理', icon: 'Bell' },
  { 
    path: '/system', 
    title: '系统管理', 
    icon: 'Setting',
    children: [
      { path: '/system/user', title: '用户管理' },
      { path: '/system/dict', title: '字典管理' },
    ]
  },
]
```

#### TEACHER 菜单
```javascript
const teacherMenus = [
  { path: '/dashboard', title: '首页', icon: 'Dashboard' },
  { path: '/event', title: '赛事查看', icon: 'Trophy' },
  { path: '/registration', title: '报名审核', icon: 'Document' },
  { path: '/schedule', title: '赛程查看', icon: 'Calendar' },
  { 
    path: '/result-manage', 
    title: '成绩管理', 
    icon: 'Medal',
    children: [
      { path: '/result', title: '成绩录入' },
      { path: '/result/ranking', title: '成绩排名' },
    ]
  },
]
```

#### STUDENT 菜单
```javascript
const studentMenus = [
  { path: '/home', title: '赛事大厅', icon: 'Home' },
  { path: '/my/registration', title: '我的报名', icon: 'Document' },
  { path: '/my/result', title: '我的成绩', icon: 'Medal' },
  { path: '/news', title: '公告通知', icon: 'Bell' },
]
```

---

## 3. 页面布局

### 3.1 整体布局

```
+------------------------------------------------------------------+
|                          Header                                   |
|  [Logo] [系统名称]                    [用户头像] [用户名] [退出]    |
+------------------------------------------------------------------+
|        |                                                          |
|        |                                                          |
|  Side  |                      Main Content                        |
|  bar   |                                                          |
|        |                                                          |
|  菜单   |                                                          |
|        |                                                          |
|        |                                                          |
+--------+----------------------------------------------------------+
```

### 3.2 列表页布局

```
+------------------------------------------------------------------+
|  [面包屑导航]                                                      |
+------------------------------------------------------------------+
|  搜索区域                                                          |
|  [输入框] [下拉框] [日期选择] [查询按钮] [重置按钮]                  |
+------------------------------------------------------------------+
|  操作按钮区                                                        |
|  [新增] [批量删除] [导入] [导出]                                    |
+------------------------------------------------------------------+
|  数据表格                                                          |
|  +--------------------------------------------------------------+ |
|  | 序号 | 字段1 | 字段2 | 字段3 | 状态 | 操作                    | |
|  +--------------------------------------------------------------+ |
|  |  1   | xxx   | xxx   | xxx   | 正常 | [详情][编辑][删除]       | |
|  |  2   | xxx   | xxx   | xxx   | 禁用 | [详情][编辑][删除]       | |
|  +--------------------------------------------------------------+ |
+------------------------------------------------------------------+
|  分页                                                              |
|  [共100条] [10条/页 v] [< 1 2 3 4 5 >] [跳至 __ 页]                |
+------------------------------------------------------------------+
```

### 3.3 表单弹窗布局

```
+------------------------------------------+
|  新增/编辑 XXX                      [X]  |
+------------------------------------------+
|                                          |
|  字段1：  [________________]             |
|                                          |
|  字段2：  [________________]             |
|                                          |
|  字段3：  [下拉选择 v      ]             |
|                                          |
|  字段4：  [日期选择        ]             |
|                                          |
|  描述：   [                 ]            |
|           [                 ]            |
|           [_________________]            |
|                                          |
+------------------------------------------+
|              [取消]  [确定]              |
+------------------------------------------+
```

---

## 4. 交互流程

### 4.1 登录流程

```
+-------------+     +-------------+     +-------------+
|   登录页    | --> |  验证账号   | --> |   首页      |
+-------------+     +-------------+     +-------------+
      |                   |
      |                   | 失败
      |                   v
      |             +-------------+
      +------------ |  错误提示   |
                    +-------------+
```

**交互说明**：
1. 用户输入用户名、密码
2. 点击登录按钮
3. 前端校验：用户名、密码不能为空
4. 调用登录接口
5. 成功：存储Token，跳转首页
6. 失败：显示错误提示

### 4.2 学生报名流程

```
+-------------+     +-------------+     +-------------+     +-------------+
|  赛事大厅   | --> |  赛事详情   | --> |  选择项目   | --> |  确认报名   |
+-------------+     +-------------+     +-------------+     +-------------+
                                                                  |
                                                                  v
                                                            +-------------+
                                                            |  报名成功   |
                                                            +-------------+
```

**交互说明**：
1. 学生浏览赛事列表
2. 点击赛事卡片进入详情
3. 查看赛事信息和项目列表
4. 选择要报名的项目
5. 点击报名按钮
6. 弹出确认对话框
7. 确认后提交报名
8. 显示报名成功提示

### 4.3 成绩录入流程

```
+-------------+     +-------------+     +-------------+     +-------------+
|  选择赛事   | --> |  选择项目   | --> |  参赛名单   | --> |  录入成绩   |
+-------------+     +-------------+     +-------------+     +-------------+
                                                                  |
                                              +-------------------+
                                              |
                                              v
                                        +-------------+
                                        |  保存成功   |
                                        +-------------+
```

**交互说明**：
1. 选择赛事
2. 选择比赛项目
3. 显示该项目的参赛人员名单
4. 逐个录入成绩
5. 点击保存
6. 系统自动计算排名
7. 显示保存成功

### 4.4 Excel导入成绩流程

```
+-------------+     +-------------+     +-------------+     +-------------+
|  下载模板   | --> |  填写数据   | --> |  上传文件   | --> |  导入结果   |
+-------------+     +-------------+     +-------------+     +-------------+
```

**交互说明**：
1. 点击"下载模板"获取Excel模板
2. 按模板格式填写成绩数据
3. 点击"导入"按钮
4. 选择Excel文件上传
5. 显示导入进度
6. 显示导入结果（成功数/失败数/错误明细）

---

## 5. 组件规范

### 5.1 表格组件

```vue
<el-table :data="tableData" v-loading="loading" border stripe>
  <el-table-column type="selection" width="50" />
  <el-table-column type="index" label="序号" width="60" />
  <el-table-column prop="name" label="名称" min-width="120" />
  <el-table-column prop="status" label="状态" width="100">
    <template #default="{ row }">
      <el-tag :type="row.status === 1 ? 'success' : 'danger'">
        {{ row.statusName }}
      </el-tag>
    </template>
  </el-table-column>
  <el-table-column label="操作" width="200" fixed="right">
    <template #default="{ row }">
      <el-button type="primary" link @click="handleView(row)">详情</el-button>
      <el-button type="primary" link @click="handleEdit(row)">编辑</el-button>
      <el-button type="danger" link @click="handleDelete(row)">删除</el-button>
    </template>
  </el-table-column>
</el-table>
```

### 5.2 搜索表单组件

```vue
<el-form :model="queryParams" inline>
  <el-form-item label="名称">
    <el-input v-model="queryParams.name" placeholder="请输入名称" clearable />
  </el-form-item>
  <el-form-item label="状态">
    <el-select v-model="queryParams.status" placeholder="请选择状态" clearable>
      <el-option label="正常" :value="1" />
      <el-option label="禁用" :value="0" />
    </el-select>
  </el-form-item>
  <el-form-item>
    <el-button type="primary" @click="handleQuery">查询</el-button>
    <el-button @click="handleReset">重置</el-button>
  </el-form-item>
</el-form>
```

### 5.3 分页组件

```vue
<el-pagination
  v-model:current-page="queryParams.page"
  v-model:page-size="queryParams.size"
  :page-sizes="[10, 20, 50, 100]"
  :total="total"
  layout="total, sizes, prev, pager, next, jumper"
  @size-change="handleQuery"
  @current-change="handleQuery"
/>
```

---

## 6. 异常提示规范

### 6.1 操作反馈

| 场景 | 提示方式 | 示例 |
|------|----------|------|
| 操作成功 | Message success | "新增成功" |
| 操作失败 | Message error | "新增失败：xxx" |
| 确认操作 | MessageBox confirm | "确定要删除吗？" |
| 表单校验 | 表单项下方红字 | "请输入名称" |
| 加载中 | Loading | 表格/按钮loading |

### 6.2 错误提示

| 错误码 | 提示信息 |
|--------|----------|
| 401 | "登录已过期，请重新登录" |
| 403 | "您没有权限执行此操作" |
| 404 | "请求的资源不存在" |
| 500 | "系统繁忙，请稍后重试" |
| 1001 | "用户名或密码错误" |
| 3001 | "您已报名该项目，请勿重复报名" |
| 3002 | "报名已截止" |

---

## 7. 响应式设计

### 7.1 断点定义

| 断点 | 宽度 | 说明 |
|------|------|------|
| xs | < 768px | 手机 |
| sm | >= 768px | 平板 |
| md | >= 992px | 小屏电脑 |
| lg | >= 1200px | 大屏电脑 |
| xl | >= 1920px | 超大屏 |

### 7.2 响应式规则

| 元素 | 大屏 | 平板 | 手机 |
|------|------|------|------|
| 侧边栏 | 展开 | 收起 | 隐藏 |
| 表格 | 完整显示 | 隐藏部分列 | 卡片模式 |
| 表单 | 多列 | 两列 | 单列 |
| 按钮 | 图标+文字 | 图标+文字 | 仅图标 |

---

## 8. 附录

### 8.1 修订历史

| 版本 | 日期 | 修订人 | 修订内容 |
|------|------|--------|----------|
| v1.0.0 | 2024-01 | Winston (Architect) | 初始版本 |

---

*文档结束*