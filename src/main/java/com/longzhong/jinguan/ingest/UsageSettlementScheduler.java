package com.longzhong.jinguan.ingest;

import com.longzhong.jinguan.common.IdempotencyConflictException;
import com.longzhong.jinguan.common.InsufficientFundsException;
import com.longzhong.jinguan.lease.LeaseService;
import java.time.Duration;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 分批重试已保存的用量扣费：按最近尝试时间轮转用户、按接收顺序处理行；余额不足时跳过该用户。 调度入口单实例运行（租约），只处理已固定归属且未结算的行。 */
@Component
@SuppressWarnings("PMD.DoNotUseThreads") // 调度任务以线程中断作为协作停止信号
public class UsageSettlementScheduler {

  private static final Logger log = LoggerFactory.getLogger(UsageSettlementScheduler.class);
  private static final String LEASE = "usage-settlement";

  private final UsageRecordRepository records;
  private final UsageRecordService usageService;
  private final UsageSettlementService settlements;
  private final LeaseService leases;
  private final int maxUsers;
  private final int maxRows;

  public UsageSettlementScheduler(
      UsageRecordRepository records,
      UsageRecordService usageService,
      UsageSettlementService settlements,
      LeaseService leases,
      @Value("${jinguan.settlement.max-users:100}") int maxUsers,
      @Value("${jinguan.settlement.max-rows-per-user:100}") int maxRows) {
    this.records = records;
    this.usageService = usageService;
    this.settlements = settlements;
    this.leases = leases;
    this.maxUsers = maxUsers;
    this.maxRows = maxRows;
  }

  @jakarta.annotation.PostConstruct
  void validateBounds() {
    if (maxUsers <= 0 || maxRows <= 0) {
      throw new IllegalStateException(
          "jinguan.settlement.max-users/max-rows-per-user 必须为正: " + maxUsers + "/" + maxRows);
    }
  }

  @Scheduled(
      fixedDelayString = "${jinguan.settlement.fixed-delay-ms:30000}",
      initialDelayString = "${jinguan.settlement.initial-delay-ms:30000}")
  public void recoverPendingUsage() {
    // Javadoc 声称的单实例执行由租约保证;recoverOnce 保持无租约以便测试直调。
    leases.run(LEASE, Duration.ofMinutes(5), this::recoverOnce);
  }

  /** 执行一轮恢复并汇总结果。 */
  public RecoveryReport recoverOnce() {
    if (Thread.currentThread().isInterrupted()) {
      return new RecoveryReport(0, 0, 0, 0);
    }
    List<String> candidateUsers =
        records.findCandidateUsers(maxUsers, UsageRecordService.RECOVERY_CANDIDATE_STATES);
    int usersProcessed = 0;
    int settled = 0;
    int stillInsufficient = 0;
    int failed = 0;
    for (String subject : candidateUsers) {
      if (Thread.currentThread().isInterrupted()) {
        break;
      }
      usersProcessed++;
      List<UsageRecordEntity> rows =
          records.findCandidateRows(subject, maxRows, UsageRecordService.RECOVERY_CANDIDATE_STATES);
      for (UsageRecordEntity row : rows) {
        if (Thread.currentThread().isInterrupted()) {
          break;
        }
        RowOutcome outcome = settleRow(row);
        if (outcome == RowOutcome.SETTLED) {
          settled++;
        } else if (outcome == RowOutcome.STILL_INSUFFICIENT) {
          stillInsufficient++;
          break; // 余额不足时跳过该用户剩余行。
        } else {
          failed++;
        }
      }
    }
    logRound(usersProcessed, settled, stillInsufficient, failed);
    return new RecoveryReport(usersProcessed, settled, stillInsufficient, failed);
  }

  private RowOutcome settleRow(UsageRecordEntity row) {
    // 先记录尝试，再更新结算结果。
    usageService.bumpRecoveryAttempt(row.getUsageId());
    try {
      var result =
          settlements.debitUsage(
              row.getSubject(),
              row.getCostCredits(),
              row.getUsageId(),
              "用量结算 " + row.getModelAlias());
      usageService.applySettlementOutcome(
          row.getUsageId(),
          result.replayed()
              ? UsageRecordService.OUTCOME_REPLAYED
              : UsageRecordService.OUTCOME_ACCEPTED);
      return RowOutcome.SETTLED;
    } catch (InsufficientFundsException e) {
      usageService.applySettlementOutcome(
          row.getUsageId(), UsageRecordService.OUTCOME_SKIPPED_INSUFFICIENT);
      return RowOutcome.STILL_INSUFFICIENT;
    } catch (IdempotencyConflictException e) {
      // 保留冲突行供后续处理。
      usageService.touchSettlementAttempt(row.getUsageId());
      log.error(
          "待结算行幂等冲突: usageId={} subject={} refId={}",
          row.getUsageId(),
          row.getSubject(),
          UsageSettlementService.usageRefId(row.getUsageId()),
          e);
      return RowOutcome.FAILED;
    } catch (RuntimeException e) {
      // 单行异常不应中断整轮。
      log.error(
          "待结算行处理异常: usageId={} subject={} cost={}",
          row.getUsageId(),
          row.getSubject(),
          row.getCostCredits(),
          e);
      return RowOutcome.FAILED;
    }
  }

  private void logRound(int users, int settled, int stillInsufficient, int failed) {
    if (settled + stillInsufficient + failed > 0) {
      log.info("待结算恢复轮完成: 用户数={} 结算={} 仍欠费={} 失败={}", users, settled, stillInsufficient, failed);
    }
  }

  private enum RowOutcome {
    SETTLED,
    STILL_INSUFFICIENT,
    FAILED
  }

  /** 单轮恢复的汇总计数。 */
  public record RecoveryReport(int usersTouched, int settled, int stillInsufficient, int failed) {}
}
