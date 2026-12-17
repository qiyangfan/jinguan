# control-console Specification

## Purpose

锦官控制台：共享控制面 admin UI + 管理域只读服务视图；提供租户、套餐、权益、策略包、目录、服务、命令与审计的读写，并只读展示服务域配置；不直连服务库、不代理服务域写。

## Requirements

### Requirement: 控制台页面与权限

控制台 SHALL 提供租户/成员/套餐/权益/策略包/目录/服务/命令/审计页面，并保留钱包/支付/价目/拓扑/绑定页；页面 SHALL 仅对授权管理员可见；共享控制读写 SHALL 不依赖运行时服务可用；服务域配置页 SHALL 只读展示服务只读 API/投影并标注来源，SHALL NOT 提供写入口；服务域写只在服务管理台。

#### Scenario: ADMIN 可见

- GIVEN ADMIN 登录
- WHEN 打开控制台
- THEN 看到共享控制页与服务域配置只读页

#### Scenario: 服务宕机仍可改共享控制

- GIVEN kongming 宕机
- WHEN 修改租户套餐
- THEN 保存成功，命令 pending

#### Scenario: 服务域配置只读

- GIVEN kongming 正常
- WHEN ADMIN 尝试修改数据源
- THEN 锦官无写入口；写只在 kongming 服务管理台

#### Scenario: 只读页降级

- GIVEN kongming 宕机
- WHEN 打开数据源页
- THEN 显示不可用/stale，不伪造数据

### Requirement: 控制台写操作安全

控制台写操作 SHALL 二次确认；租户/套餐/策略/目录变更 SHALL 要求原因；结果 SHALL 展示审计标识；SHALL NOT 提供任意 SQL 入口。

#### Scenario: 缺原因拒绝

- WHEN 提交套餐变更未填原因
- THEN 前端阻止，服务端 400

#### Scenario: 审计回执

- WHEN 停用租户
- THEN 显示结果与审计标识

### Requirement: 响应式数据列表使用单一列定义

列表的桌面表格与移动卡片 MUST 由同一份列声明、行键和行操作定义驱动；数值列桌面端右对齐并使用等宽数字，移动端按标签在上、数值在下呈现。

#### Scenario: 两种视图字段一致

- **GIVEN** 管理员在桌面端或移动端查看同一列表记录
- **WHEN** 列表切换表格与卡片布局
- **THEN** 两种布局中声明展示的字段、格式化结果与行操作保持一致

#### Scenario: 数值列遵循响应式格式

- **GIVEN** 列表声明了金额或数量列
- **WHEN** 列表分别以桌面表格和移动卡片显示
- **THEN** 桌面数值右对齐且使用等宽数字，移动数值位于标签下方并使用等宽数字
