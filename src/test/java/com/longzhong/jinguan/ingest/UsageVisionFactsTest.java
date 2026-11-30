package com.longzhong.jinguan.ingest;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.longzhong.jinguan.common.IdempotencyConflictException;
import com.longzhong.jinguan.user.PrincipalEntity;
import com.longzhong.jinguan.user.PrincipalRepository;
import com.longzhong.jinguan.wallet.WalletService;
import java.util.List;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

/** 视觉 token 属于不可变计费事实:同 ID 不同值必须在资金写入前拒绝。 */
@SpringBootTest
@TestPropertySource(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:jinguan-vision-facts;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password="
    })
class UsageVisionFactsTest {

  @Autowired IngestService ingest;
  @Autowired UsageRecordRepository usageRecords;
  @Autowired ApiKeyBindingRepository bindings;
  @Autowired PrincipalRepository users;
  @Autowired WalletService wallet;

  private String newUser(String username) {
    return users.save(PrincipalEntity.jit("sub-" + username, username)).getSubject();
  }

  private IngestUsageRow row(String id, String keyId, long cost, long visionTokens) {
    return new IngestUsageRow(
        id,
        "req-" + id,
        "t1",
        keyId,
        "deepseek",
        "deepseek-chat",
        "deepseek-v4-pro",
        false,
        "ok",
        null,
        10,
        20,
        0,
        0,
        visionTokens,
        false,
        cost,
        "CNY",
        120L,
        300L,
        "2026-10-02T00:00:00Z");
  }

  @Test
  void sameIdDifferentVisionTokensRejectedBeforeFunds() {
    String subject = newUser("vision-u1");
    bindings.save(new ApiKeyBindingEntity("mk-vision", subject));
    wallet.credit(subject, 1_000, WalletService.REASON_MANUAL_TOPUP, "vision-seed", null, null);

    ingest.accept(List.of(row("vision-fact-1", "mk-vision", 100, 4)));
    Assertions.assertThrows(
        IdempotencyConflictException.class,
        () -> ingest.accept(List.of(row("vision-fact-1", "mk-vision", 100, 9))),
        "同 ID 不同视觉 token 属计费事实冲突");

    var stored = usageRecords.findByUsageId("vision-fact-1").orElseThrow();
    assertEquals(4, stored.getVisionTokens(), "旧视觉 token 不可改写");
    assertEquals(900, wallet.balance(subject), "冲突不产生第二笔扣款");
  }
}
