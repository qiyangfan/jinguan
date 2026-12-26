# Tasks

- [x] 1. 问题1 命令队列调度索引：V34__scheduler_query_indexes.sql 补 (status, claimed_at) 与 (status, finished_at)
- [x] 2. 问题2 Modulith 声明门禁：24 包 package-info + @ApplicationModule(allowedDependencies)，新增 ModulithDeclaredDepsTest 断言全覆盖
- [x] 3. 问题3 三根管子 schema 单源：pricing-view/topology-payload/key-revocations 三 schema + ControlContractTypesTest 反射断言字段全覆盖
- [x] 4. 问题4 audit→security 穿透收口：BreakGlass 审计实体/仓储/事件移入 audit 包，security 经 BreakGlassIssuedEvent 解耦
- [x] 5. 问题5 saga→command 端口统一：SagaCommandGateway（command 包）+ Adapter（saga 包），SagaService 全走端口
- [x] 6. 问题6 create 唯一键竞态 409 化：saveAndFlush + requiresNew 重读胜方 + ConflictException(带 cause)，CreateKeyRaceConflictTest 5 并发用例
- [x] 7. 问题7 WalletService 重放不清暂停标记：!result.replayed() 才 clearIfSuspended
- [x] 8. 问题8 词汇枚举收敛：AlertStatus/AuditResults/BindingStatus/PolicyStatus/ProjectionState/TenantStatus/InstanceHealth/MockOrderStatus.UNKNOWN，AuditActions 加 TENANT_MEMBER_ENABLE
- [x] 9. 问题9 告警通道策略化：AlertChannel 接口 + Webhook/Email 实现 + List 注入
- [x] 10. 连带缺陷：JwtService.LoginUser 提为 security/LoginUser record，11 控制器改 import
- [x] 11. 连带缺陷：SnapshotService 安全段集合派生，删 ControlSnapshot.securitySectionsFor 硬编码
- [x] 12. 连带缺陷：审计归档列名漂移防线（ControlBoundaryRulesTest 解析 V18 与 INSERT 列清单比对）
- [x] 13. 连带缺陷：UsageEventRepository.deleteAggregatedBefore @Modifying 批量删
- [x] 14. 细节：V6 账本 UPDATE 豁免登记 migration-guard-baseline.txt；SchemaSnapshotDocTest 生成 docs/schema-snapshot.md + scripts/check-schema-snapshot.sh 进 CI
- [x] 15. 细节：OIDC 超时可配（OidcProperties→HttpClient）；application.yml 注释露出调度键清单；pom cyclonedx 属性化
- [x] 16. 前端：TopologyPage 拆 features/topology-draft/；use-heuristic-page/use-mutation-feedback 收编 11 页；mono-id/status-meta 合并/money BigInt/knip 死代码清理/httpErrorMessage/control-api 类型收口/renderRowMenu
- [x] 17. 全量验证：mvn verify 237 绿（PG 6 用例实跑）、前端 tsc+vitest 134+build 绿、门禁零违规、CI 新增 schema snapshot drift gate
- [x] 18. 修复 diff 独立复核：116 改 + 45 新文件逐项对应修复清单，无顺手改动混入
