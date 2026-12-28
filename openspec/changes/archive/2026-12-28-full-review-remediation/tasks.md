# Tasks

- [x] 1. 本地服务身份检查禁用标记：`LocalServiceAuthenticator` 与 `ServiceAuthConfig` 对齐托管模式；新增 `LocalServiceIdentityDisabledIntegrationTest`
- [x] 2. 分块请求体超限拦截：`ControlRequestSizeFilter` 对长度未知请求按实际字节限制并处理超限；新增 `ControlRequestSizeFilterTest` 与集成覆盖
- [x] 3. 服务投影并发与契约校验：`ProjectionService` 按请求开始时间拒绝旧写、`ServiceReadClient` 校验 `service_id`、不匹配返回 UNKNOWN 且不缓存；`ServiceProjectionIntegrationTest` 覆盖并发与错配
- [x] 4. 并发创建唯一键冲突收口：命令幂等写入拆 `CommandSubmitWriter` 独立事务并重读已有命令；租户成员、套餐绑定、服务注册冲突转业务响应
- [x] 5. Saga 补偿引用与超时：清理同时保护步骤引用和流程上下文补偿引用并批量查询；补偿开始重置等待起点；补集成回归
- [x] 6. 告警回退 JSON 与投递安全：序列化失败回退使用 Jackson 输出合法 JSON；告警通道与调度器响应中断并检查丢租，不写回旧状态
- [x] 7. 租约生命周期：新增 `LeaseRenewalConfiguration` 独立续租调度池，`LeaseService` 支持续租、丢租中断和 `currentRunLost()` 协作停止；补 `LeaseLifecycleIntegrationTest`
- [x] 8. 告警 SMTP 超时：`application.yml` 增加连接/读写超时环境变量默认值，`docs/control-ha.md` 同步语义；补 `AlertDeliveryLeaseGuardTest`
- [x] 9. 用量事件清理分批：`UsageEventService` 按 `jinguan.usage.purge-batch-size` 主键分批、每批独立事务；新增 `UsageEventPurgeBatchIntegrationTest`
- [x] 10. 审计导出与查询：CSV 公式起始字符安全处理，查询列名显式化去除 `SELECT *`
- [x] 11. 事务与规范收口：相关写事务补齐 `rollbackFor = Exception.class`，架构测试校验；静态检查豁免按 PMD/SpotBugs 精确登记
- [x] 12. 前端登录与身份展示：登录配置检查区分未配置与请求失败并可重试；JWT 用户名按 UTF-8 解码；补测试
- [x] 13. 前端页面行为：移动入口、服务/流程错误与空状态、统一时间格式、拓扑删除确认弹窗、卡片标题与顶层间距、暗色主题变量补齐
- [x] 14. 前端移动适配：移动卡片标签/值上下布局、移动断点输入框与下拉框 44px 触控高度；补组件单测与 E2E 覆盖
- [x] 15. 文档与归档：重写本地 `HANDOFF.md`（仓库忽略，不入库）、更新 `README.md` 演进登记、归档本 change 至 `openspec/changes/archive/2026-12-28-full-review-remediation`
- [x] 16. 验证：后端 `mvn verify` 249 测试全绿；前端 CI 全部门禁与浏览器测试通过；`git diff --check` 与 OpenSpec 校验通过
