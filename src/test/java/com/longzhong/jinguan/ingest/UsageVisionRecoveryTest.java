package com.longzhong.jinguan.ingest;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.longzhong.jinguan.wallet.WalletService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

/** 待结算候选与恢复必须保留视觉 token,避免多模态明细在补扣后丢失。 */
@SpringBootTest
@TestPropertySource(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:jinguan-vision-recovery;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "jinguan.settlement.fixed-delay-ms=3600000",
      "jinguan.settlement.initial-delay-ms=3600000"
    })
class UsageVisionRecoveryTest extends UsageSettlementTestSupport {

  @Test
  void pendingRowRetainsVisionTokensAcrossRecovery() {
    String subject = newUser("vision-rec-user");
    bindings.save(new ApiKeyBindingEntity("mk-vision-rec", subject));
    usageRecords.save(
        UsageRecordEntity.of(
            row("vision-rec-1", "mk-vision-rec", 100, 7),
            subject,
            UsageRecordService.OUTCOME_PENDING));
    wallet.credit(subject, 1_000, WalletService.REASON_MANUAL_TOPUP, "vision-rec-seed", null, null);

    // 候选原生查询必须带回视觉 token,恢复后原行明细不变。
    assertEquals(
        7,
        usageRecords
            .findCandidateRows(subject, 10, UsageRecordService.RECOVERY_CANDIDATE_STATES)
            .getFirst()
            .getVisionTokens(),
        "候选查询需包含 vision_tokens");
    assertEquals(1, scheduler.recoverOnce().settled(), "视觉 token 行正常补扣");
    assertEquals(
        7,
        usageRecords.findByUsageId("vision-rec-1").orElseThrow().getVisionTokens(),
        "恢复不丢视觉 token");
  }
}
