package com.longzhong.jinguan.wallet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.longzhong.jinguan.common.IdempotencyConflictException;
import com.longzhong.jinguan.common.InsufficientFundsException;
import com.longzhong.jinguan.user.PrincipalEntity;
import com.longzhong.jinguan.user.PrincipalRepository;
import com.longzhong.jinguan.user.SuspensionService;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

/** 验证 refId 的重放或冲突优先于余额不足判断。 */
@SpringBootTest
@TestPropertySource(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:jinguan-replay;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
    })
class WalletReplayAdjudicationTest {

  @Autowired WalletService wallet;
  @Autowired PrincipalRepository users;
  @Autowired LedgerEntryRepository ledger;
  @Autowired SuspensionService suspension;

  private String newUser(String username) {
    return users.save(PrincipalEntity.jit("sub-" + username, username)).getSubject();
  }

  @Test
  void lowBalanceSameRefIdReplaysWithoutSuspension() {
    String subject = newUser("replay-u1");
    wallet.credit(subject, 100, WalletService.REASON_MANUAL_TOPUP, "replay-seed-1", null, null);
    wallet.debit(
        subject, 60, WalletService.REASON_USAGE, "usage:replay-r1", null, null); // 余额 100→40

    // 余额不足时，同键同载荷仍应判为重放。
    var result =
        wallet.debit(subject, 60, WalletService.REASON_USAGE, "usage:replay-r1", null, null);

    assertTrue(result.replayed(), "低余额下已扣分录重投应返回重放");
    assertEquals(40, wallet.balance(subject), "重放不改变余额");
    assertTrue(ledger.findByRefId("usage:replay-r1").isPresent(), "同 refId 分录存在");
    assertFalse(users.findSuspendedSubjects().contains(subject), "合法重放不得置位业务停服");
  }

  @Test
  void lowBalanceConflictingPayloadRemainsConflict() {
    String subject = newUser("replay-u2");
    wallet.credit(subject, 100, WalletService.REASON_MANUAL_TOPUP, "replay-seed-2", null, null);
    wallet.debit(subject, 60, WalletService.REASON_USAGE, "usage:replay-r2", null, null); // 余额 40

    // 同键载荷不同应报幂等冲突。
    assertThrows(
        IdempotencyConflictException.class,
        () -> wallet.debit(subject, 50, WalletService.REASON_USAGE, "usage:replay-r2", null, null));
    assertEquals(40, wallet.balance(subject), "冲突不新增分录");
    assertFalse(users.findSuspendedSubjects().contains(subject), "冲突不置位停服");
  }

  @Test
  void concurrentSameKeyConvergesReplaySemantics() throws Exception {
    String subject = newUser("replay-u3");
    wallet.credit(subject, 60, WalletService.REASON_MANUAL_TOPUP, "replay-seed-3", null, null);
    // 并发同键下，败方应得到重放而非异常或欠费。
    int threads = 12;
    CountDownLatch latch = new CountDownLatch(1);
    AtomicInteger replayed = new AtomicInteger();
    AtomicInteger rejected = new AtomicInteger();
    AtomicInteger conflicts = new AtomicInteger();

    List<CompletableFuture<Void>> futures = new ArrayList<>();
    for (int i = 0; i < threads; i++) {
      futures.add(
          CompletableFuture.runAsync(() -> {
            try {
              latch.await();
            } catch (InterruptedException e) {
              throw new IllegalStateException("并发等待被中断", e);
            }
            try {
              var r =
                  wallet.debit(
                      subject, 60, WalletService.REASON_USAGE, "usage:replay-r3", null, null);
              if (r.replayed()) {
                replayed.incrementAndGet();
              }
            } catch (InsufficientFundsException e) {
              rejected.incrementAndGet();
            } catch (IdempotencyConflictException e) {
              conflicts.incrementAndGet();
            }
          }));
    }
    latch.countDown();
    CompletableFuture.allOf(futures.toArray(CompletableFuture[]::new)).join();

    assertEquals(threads - 1, replayed.get(), "除首笔外全部收敛为重放");
    assertEquals(0, rejected.get(), "并发同键同载荷不得误报欠费");
    assertEquals(0, conflicts.get(), "同载荷不得误报冲突");
    assertEquals(0, wallet.balance(subject), "终态余额 = 60 - 60");
    assertTrue(ledger.findByRefId("usage:replay-r3").isPresent(), "同 refId 分录存在");
  }

  @Test
  void replayDoesNotClearSuspendedStatus() {
    String subject = newUser("replay-u4");
    wallet.credit(subject, 100, WalletService.REASON_MANUAL_TOPUP, "replay-seed-4", null, null);
    wallet.debit(subject, 100, WalletService.REASON_USAGE, "usage:replay-r4", null, null);
    suspension.markSuspended(subject); // 余额清零后置位欠费停服。

    // 同键同载荷重放未入新资金,不得顺带清掉停服状态;真实恢复只能来自新充值。
    var result =
        wallet.debit(subject, 100, WalletService.REASON_USAGE, "usage:replay-r4", null, null);

    assertTrue(result.replayed(), "停服用户同键重投应返回重放");
    assertTrue(suspension.suspendedSubjects().contains(subject), "重放不得清除停服状态");
    wallet.credit(subject, 50, WalletService.REASON_MANUAL_TOPUP, "replay-seed-4b", null, null);
    assertFalse(suspension.suspendedSubjects().contains(subject), "新入账资金应清除停服状态");
  }
}
