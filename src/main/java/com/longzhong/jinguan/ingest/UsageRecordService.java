package com.longzhong.jinguan.ingest;

import com.longzhong.jinguan.common.IdempotencyConflictException;
import com.longzhong.jinguan.common.LedgerRefs;
import java.time.Instant;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/** 保存用量事实并更新结算结果投影；资金事实以账本分录为准。 */
@Service
public class UsageRecordService {

  public static final String OUTCOME_PENDING = "pending";
  public static final String OUTCOME_ACCEPTED = "accepted";
  public static final String OUTCOME_REPLAYED = "replayed";
  public static final String OUTCOME_SKIPPED_UNBOUND = "skipped_unbound";
  public static final String OUTCOME_SKIPPED_FREE = "skipped_free";
  public static final String OUTCOME_SKIPPED_INSUFFICIENT = "skipped_insufficient";

  private final UsageRecordRepository records;
  private final TransactionTemplate tx;

  /** 结算终态集合：终态不降级判断的唯一出处（问题9收敛）。 */
  static final java.util.Set<String> SETTLED_STATES =
      java.util.Set.of(OUTCOME_ACCEPTED, OUTCOME_REPLAYED);

  /** 恢复候选状态集合：恢复调度扫描的唯一出处。 */
  static final java.util.Set<String> RECOVERY_CANDIDATE_STATES =
      java.util.Set.of(OUTCOME_PENDING, OUTCOME_SKIPPED_INSUFFICIENT);

  public UsageRecordService(
      UsageRecordRepository records,
      org.springframework.transaction.PlatformTransactionManager tm) {
    this.records = records;
    this.tx = new TransactionTemplate(tm);
  }

  /** 保存或校验用量行；不得在外部事务内调用，唯一键冲突后在新事务中重读。 */
  public String reserve(IngestUsageRow row, String boundUser, boolean billable) {
    if (TransactionSynchronizationManager.isActualTransactionActive()) {
      throw new IllegalStateException("UsageRecordService.reserve 不得在外部事务内调用");
    }
    try {
      return tx.execute(s -> reserveRow(row, boundUser, billable));
    } catch (DataIntegrityViolationException e) {
      // 并发插入同一 usage_id 时，在新事务中重读并更新已有行。
      return tx.execute(s -> reserveRow(row, boundUser, billable));
    }
  }

  /** 更新结算结果和尝试时间；不降低已结算终态，也不重复增加尝试次数。 */
  public void applySettlementOutcome(String usageId, String outcome) {
    Instant now = Instant.now();
    tx.executeWithoutResult(
        s -> records.applySettlementOutcome(usageId, outcome, now, SETTLED_STATES));
  }

  /** 记录一次恢复尝试，不改变结算结果。 */
  public void bumpRecoveryAttempt(String usageId) {
    Instant now = Instant.now();
    tx.executeWithoutResult(s -> records.bumpRecoveryAttempt(usageId, now));
  }

  /** 仅刷新结算尝试时间。 */
  public void touchSettlementAttempt(String usageId) {
    Instant now = Instant.now();
    tx.executeWithoutResult(s -> records.touchSettlementAttempt(usageId, now));
  }

  private String reserveRow(IngestUsageRow row, String boundUser, boolean billable) {
    var existing = records.findByUsageId(row.ID()).orElse(null);
    if (existing == null) {
      String outcome = initialOutcome(boundUser, billable);
      records.save(UsageRecordEntity.of(row, boundUser, outcome));
      return boundUser;
    }
    if (!existing.billingFactsEqual(row)) {
      // 相同 ID 的计费事实不一致时拒绝写账，不覆盖原记录。
      throw new IdempotencyConflictException(LedgerRefs.forUsage(row.ID()));
    }
    String pinned = existing.getSubject() != null ? existing.getSubject() : boundUser;
    records.bumpAttemptAndTransition(
        row.ID(), initialOutcome(pinned, billable), pinned, Instant.now(), SETTLED_STATES);
    return pinned;
  }

  private String initialOutcome(String user, boolean billable) {
    if (!billable) {
      return OUTCOME_SKIPPED_FREE;
    }
    return user == null ? OUTCOME_SKIPPED_UNBOUND : OUTCOME_PENDING;
  }

  /** 查询用户用量明细，按新到旧分页。 */
  @Transactional(readOnly = true, rollbackFor = Exception.class)
  public Page<UsageRecordEntity> byUser(String subject, int page, int size) {
    return records.findBySubjectOrderByIdDesc(subject, PageRequest.of(page, Math.min(size, 200)));
  }
}
