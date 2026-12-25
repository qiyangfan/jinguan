# Tasks

- [x] 1. 问题1 限流过滤器迁出 alerts：新建 ratelimit 包（Filter/SizeFilter/Configuration 平移）、AuthRateLimitFilter 改用 common.FixedWindowRateLimiter、删 alerts 旧三件、测试 import 更新
- [x] 2. 问题2 调度器租约骨架统一：LeaseService.run 收编 12 个调度器，清理任务只留业务体，时间单位统一
- [x] 3. 问题3 Saga 蓝图化：SagaBlueprint/SagaBlueprints/TenantOnboardBlueprint，SagaService 去类型分支
- [x] 4. 问题4 ingest 状态参数化：UsageRecordRepository 绑定参数 + UsageRecordService 状态常量，调用方与测试同步
- [x] 5. 问题5 ProjectionService 事务拆分：TransactionTemplate 小事务 + 事务外抓取 + 显式 save 兜底
- [x] 6. 问题6 MockOrderStatus 枚举收敛支付状态魔法值
- [x] 7. 问题7 管理操作审计补齐：ChangeReason 必填校验、PricingAdminController/AdminPrincipalController/WalletController 落审计、ReasonActionDialog 前端收编、api-types 重新生成
- [x] 8. 问题8 键前缀收敛：DomainKeys/EntitlementKeys/LedgerRefs/ClientIps 常量化，全库无残留字面量
- [x] 9. 问题9 Saga 步骤引用防线：SagaCommandReferences 接口（command 包）+ 实现（saga 包），purgeFinished 引用保留 + 审计
- [x] 10. 问题10 破窗审计解耦：BreakGlassIssuedEvent + BreakGlassAuditMirror（AFTER_COMMIT）
- [x] 11. openapi.json 重新导出（jmxPort 19001 修复导出失败）+ web contracts:gen
- [x] 12. 全量验证：mvn test 226 绿、checkstyle 0 违规、-Popenapi verify 成功
- [x] 13. 复审循环：子代理逐文件复审，3 个低级别观察项闭环（幂等键单次归一化、重放跳过校验补注释、契约文档补齐）
