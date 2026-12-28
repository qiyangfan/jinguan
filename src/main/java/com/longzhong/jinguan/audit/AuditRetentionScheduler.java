package com.longzhong.jinguan.audit;

import com.longzhong.jinguan.lease.LeaseService;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** 保留期归档清理(审计与破窗审计);单实例租约执行,避免多实例重复清理。 */
@Component
@SuppressWarnings("PMD.DoNotUseThreads") // 调度任务以线程中断作为协作停止信号
public class AuditRetentionScheduler {

  private static final String LEASE = "audit-retention";

  private final AuditRetentionService retention;
  private final BreakGlassAuditRepository breakGlassAudits;
  private final TransactionTemplate requiresNew;
  private final LeaseService leases;
  private final int retentionDays;

  public AuditRetentionScheduler(
      AuditRetentionService retention,
      BreakGlassAuditRepository breakGlassAudits,
      LeaseService leases,
      PlatformTransactionManager transactionManager,
      @Value("${jinguan.audit.online-retention-days:180}") int retentionDays) {
    this.retention = retention;
    this.breakGlassAudits = breakGlassAudits;
    this.leases = leases;
    this.requiresNew = new TransactionTemplate(transactionManager);
    this.retentionDays = retentionDays;
  }

  @Scheduled(
      fixedDelayString = "${jinguan.audit.cleanup-interval-seconds:3600}",
      initialDelayString = "${jinguan.audit.cleanup-initial-delay-seconds:60}",
      timeUnit = java.util.concurrent.TimeUnit.SECONDS)
  public void cleanup() {
    leases.run(LEASE, Duration.ofMinutes(30), this::cleanupOnce);
  }

  /** 归档并清理在线审计与破窗审计(破窗审计须在独立事务中写库,archiveAndPurge 自管事务)。 */
  void cleanupOnce() {
    if (Thread.currentThread().isInterrupted()) {
      return;
    }
    Instant cutoff = Instant.now().minus(retentionDays, ChronoUnit.DAYS);
    retention.archiveAndPurge(cutoff);
    if (Thread.currentThread().isInterrupted()) {
      return;
    }
    requiresNew.executeWithoutResult(status -> breakGlassAudits.deleteByIssuedAtBefore(cutoff));
  }
}
