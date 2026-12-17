package com.longzhong.jinguan.ingest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.longzhong.jinguan.IngestTestSupport;
import com.longzhong.jinguan.common.IdempotencyConflictException;
import com.longzhong.jinguan.user.PrincipalEntity;
import com.longzhong.jinguan.user.PrincipalRepository;
import com.longzhong.jinguan.wallet.LedgerEntryRepository;
import com.longzhong.jinguan.wallet.WalletService;
import java.util.List;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/** 验证用量事实不可变、首次归属固定、终态不降级及可靠保存要求。 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:jinguan-facts;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "jinguan.service-auth.local-token=test-service-token",
    })
class UsageFactsAttributionTest {

  private static final String PROVIDER = "deepseek";
  private static final String MODEL = "deepseek-chat";
  private static final String CURRENCY = "CNY";
  private static final String KEY_F2 = "mk-f2";
  private static final String FACT_1 = "fact-1";
  private static final String FACT_3 = "fact-3";
  private static final String FACT_6 = "fact-6";

  @Autowired MockMvc mvc;
  @Autowired IngestService ingest;
  @Autowired UsageRecordRepository usageRecords;
  @Autowired UsageRecordService usageService;
  @Autowired ApiKeyBindingRepository bindings;
  @Autowired PrincipalRepository users;
  @Autowired WalletService wallet;
  @Autowired LedgerEntryRepository ledger;

  private String newUser(String username) {
    return users.save(PrincipalEntity.jit("sub-" + username, username)).getSubject();
  }

  private IngestUsageRow row(String id, String keyId, long cost) {
    return new IngestUsageRow(
        id,
        "req-" + id,
        "t1",
        keyId,
        PROVIDER,
        MODEL,
        "deepseek-v4-pro",
        false,
        "ok",
        null,
        10,
        20,
        0,
        0,
        0,
        false,
        cost,
        CURRENCY,
        120L,
        300L,
        "2026-10-02T00:00:00Z");
  }

  @Test
  void sameIdDifferentBillingFactsRejectedBeforeFunds() {
    String subject = newUser("facts-u1");
    bindings.save(new ApiKeyBindingEntity("mk-f1", subject));
    wallet.credit(subject, 1_000, WalletService.REASON_MANUAL_TOPUP, "facts-seed-1", null, null);

    ingest.accept(List.of(row(FACT_1, "mk-f1", 100)));

    // 同 ID 不同费用返回冲突，且不改变原事实。
    Assertions.assertThrows(
        IdempotencyConflictException.class,
        () -> ingest.accept(List.of(row(FACT_1, "mk-f1", 200))));
    var stored = usageRecords.findByUsageId(FACT_1).orElseThrow();
    assertEquals(100, stored.getCostCredits(), "旧计费事实不可改写");
    assertEquals(UsageRecordService.OUTCOME_ACCEPTED, stored.getFinalOutcome(), "终态保持 accepted");
    assertEquals(900, wallet.balance(subject), "冲突不产生第二笔扣款");
    UsageLedgerAssertions.assertUsageEntry(
        ledger, FACT_1, subject, 100, "用量 deepseek/deepseek-chat");
  }

  @Test
  void sameFactRedeliveryUsesOneLedgerEntry() {
    String subject = newUser("facts-replay");
    bindings.save(new ApiKeyBindingEntity("mk-replay", subject));
    wallet.credit(
        subject, 1_000, WalletService.REASON_MANUAL_TOPUP, "facts-replay-seed", null, null);

    var first = ingest.accept(List.of(row("fact-replay", "mk-replay", 100)));
    var replay = ingest.accept(List.of(row("fact-replay", "mk-replay", 100)));

    assertEquals(1, first.accepted(), "首次接收完成扣款");
    assertEquals(1, replay.replayed(), "同一事实重投按幂等重放");
    assertEquals(900, wallet.balance(subject), "幂等重放不得再次扣款");
    assertEquals(1, ledger.findByRefId("usage:fact-replay").stream().count(), "同一用量重投只保留一笔账本分录");
  }

  @Test
  void keyRebindHistoricalRowStaysWithOriginalUser() {
    String u1 = newUser("facts-u2a");
    String u2 = newUser("facts-u2b");
    bindings.save(new ApiKeyBindingEntity(KEY_F2, u1));
    // 欠费用量留存并固定归属。
    ingest.accept(List.of(row("fact-2", KEY_F2, 100)));

    // key 重绑后，旧用量仍归属原用户。
    bindings.save(new ApiKeyBindingEntity(KEY_F2, u2));
    wallet.credit(u1, 1_000, WalletService.REASON_MANUAL_TOPUP, "facts-seed-2", null, null);
    var result = ingest.accept(List.of(row("fact-2", KEY_F2, 100)));

    assertEquals(1, result.replayed() + result.accepted(), "旧行应完成结算(重放或新扣)");
    var stored = usageRecords.findByUsageId("fact-2").orElseThrow();
    assertEquals(u1, stored.getSubject(), "重绑不得转嫁既有用量归属");
    assertEquals(900, wallet.balance(u1), "向原归属用户结算");
    assertEquals(0, wallet.balance(u2), "不得向新绑定用户扣款");
  }

  @Test
  void settledProjectionNeverDowngraded() {
    String subject = newUser("facts-u3");
    bindings.save(new ApiKeyBindingEntity("mk-f3", subject));
    wallet.credit(subject, 1_000, WalletService.REASON_MANUAL_TOPUP, "facts-seed-3", null, null);
    ingest.accept(List.of(row(FACT_3, "mk-f3", 100)));

    // 已结算状态不可降级。
    usageService.applySettlementOutcome(FACT_3, UsageRecordService.OUTCOME_SKIPPED_INSUFFICIENT);
    usageService.applySettlementOutcome(FACT_3, UsageRecordService.OUTCOME_PENDING);
    var stored = usageRecords.findByUsageId(FACT_3).orElseThrow();
    assertEquals(UsageRecordService.OUTCOME_ACCEPTED, stored.getFinalOutcome(), "accepted 不降级");

    // replayed 终态同样不可降级。
    usageService.applySettlementOutcome(FACT_3, UsageRecordService.OUTCOME_REPLAYED);
    usageService.applySettlementOutcome(FACT_3, UsageRecordService.OUTCOME_SKIPPED_INSUFFICIENT);
    stored = usageRecords.findByUsageId(FACT_3).orElseThrow();
    Assertions.assertNotEquals(
        UsageRecordService.OUTCOME_SKIPPED_INSUFFICIENT, stored.getFinalOutcome(), "终态不降级");
  }

  @Test
  void unboundRowRedeliveredWhileStillUnboundKeepsNullAttribution() {
    // 未绑定重投不创建新行，attempts 加一且归属仍为空。
    ingest.accept(List.of(row(FACT_6, "mk-f6", 100)));
    var second = ingest.accept(List.of(row(FACT_6, "mk-f6", 100)));
    assertEquals(1, second.skippedUnbound(), "仍按未绑定跳过");
    var stored = usageRecords.findByUsageId(FACT_6).orElseThrow();
    Assertions.assertNull(stored.getSubject(), "未解析归属前 subject 保持空");
    assertEquals(
        UsageRecordService.OUTCOME_SKIPPED_UNBOUND,
        stored.getFinalOutcome(),
        "未绑定终态保持 skipped_unbound");
    assertEquals(2, stored.getAttempts(), "重投恰计一次");
    assertEquals(
        1,
        usageRecords.findAll().stream().filter(r -> FACT_6.equals(r.getUsageId())).count(),
        "重投不得创建新行");
  }

  @Test
  void reserveFailureIsNon2xxAndLeavesNoFundsEntry() throws Exception {
    String subject = newUser("facts-u4");
    bindings.save(new ApiKeyBindingEntity("mk-f4", subject));
    wallet.credit(subject, 1_000, WalletService.REASON_MANUAL_TOPUP, "facts-seed-4", null, null);

    // 超长 usage_id 无法保存时返回非 2xx，且不新增账本分录。
    String longId = "x".repeat(65);
    String row =
        "{\"ID\":\""
            + longId
            + "\",\"RequestID\":\"r\",\"APIKeyID\":\"mk-f4\",\"Provider\":\"p\","
            + "\"ModelAlias\":\"m\",\"Stream\":false,\"Status\":\"ok\","
            + "\"ErrorClass\":\"\",\"PromptTokens\":1,"
            + "\"CompletionTokens\":1,\"ReasoningTokens\":0,\"CachedTokens\":0,"
            + "\"VisionTokens\":0,\"Estimated\":false,\"CostCredits\":100,\"Currency\":\"CNY\","
            + "\"LatencyTotalMs\":10}";
    IngestTestSupport.usage(mvc, row).andExpect(status().is5xxServerError());
    Assertions.assertTrue(
        usageRecords.findAll().stream().noneMatch(r -> longId.equals(r.getUsageId())),
        "存储失败的行不得落库");
    assertEquals(1_000, wallet.balance(subject), "未保存的行不得扣款");
  }

  @Test
  void unboundRowKeepsOutcomeUntilRedeliveredAfterBinding() {
    String subject = newUser("facts-u5");
    // key 未绑定时保留未绑定明细。
    ingest.accept(List.of(row("fact-5", "mk-f5", 100)));
    var stored = usageRecords.findByUsageId("fact-5").orElseThrow();
    assertEquals(UsageRecordService.OUTCOME_SKIPPED_UNBOUND, stored.getFinalOutcome(), "未绑定首投终态");

    // 补绑定不会追收历史行。
    bindings.save(new ApiKeyBindingEntity("mk-f5", subject));
    wallet.credit(subject, 1_000, WalletService.REASON_MANUAL_TOPUP, "facts-seed-5", null, null);
    stored = usageRecords.findByUsageId("fact-5").orElseThrow();
    assertEquals(UsageRecordService.OUTCOME_SKIPPED_UNBOUND, stored.getFinalOutcome(), "未重投不自动追收");
    Assertions.assertNull(stored.getSubject(), "未解析归属前 subject 保持空");
  }

  @Test
  void unboundRowSettlesOnRedelivery() {
    String subject = newUser("facts-u7");
    ingest.accept(List.of(row("fact-7", "mk-f7", 100)));
    bindings.save(new ApiKeyBindingEntity("mk-f7", subject));
    wallet.credit(subject, 1_000, WalletService.REASON_MANUAL_TOPUP, "facts-seed-7", null, null);

    // 重投后解析归属并结算。
    var result = ingest.accept(List.of(row("fact-7", "mk-f7", 100)));
    assertEquals(1, result.accepted(), "绑定后重投应完成结算");
    var stored = usageRecords.findByUsageId("fact-7").orElseThrow();
    assertEquals(subject, stored.getSubject(), "重投后归属解析为新绑定用户");
    assertEquals(UsageRecordService.OUTCOME_ACCEPTED, stored.getFinalOutcome(), "重投后终态 accepted");
    assertEquals(900, wallet.balance(subject), "结算扣款 100 后余额 900");
  }
}
