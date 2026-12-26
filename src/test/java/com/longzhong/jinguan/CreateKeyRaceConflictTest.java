package com.longzhong.jinguan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.longzhong.jinguan.catalog.CatalogService;
import com.longzhong.jinguan.common.ConflictException;
import com.longzhong.jinguan.entitlement.EntitlementService;
import com.longzhong.jinguan.policy.PolicyService;
import com.longzhong.jinguan.pricing.PricingService;
import com.longzhong.jinguan.tenant.TenantService;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

/**
 * 并发同键创建必须收敛为单个成功:其余调用方以 ConflictException(409)拒绝, 不得裸抛 DataIntegrityViolationException(500)。价目
 * upsert 语义下败方转更新,全部成功。
 */
@SpringBootTest
@SuppressWarnings("PMD.DoNotUseThreads") // 唯一键竞争必须用真实线程验证
@TestPropertySource(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:jinguan-create-race;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
    })
class CreateKeyRaceConflictTest {

  private static final String REASON = "并发竞争回归测试";
  private static final String ACTOR = "actor-race";
  private static final String ROLE = "OWNER";
  private static final String TENANT_NAME = "竞争租户";
  private static final String CONFLICT_MSG = "败方必须以冲突拒绝而非 500";
  private static final String CONFLICT_PATH = "竞后重复创建应走既有键冲突路径";

  @Autowired TenantService tenants;
  @Autowired CatalogService catalog;
  @Autowired EntitlementService entitlements;
  @Autowired PolicyService policies;
  @Autowired PricingService pricing;

  @Test
  void tenantCreateRaceConvergesToConflict() {
    String key = "race-tenant-key";
    String create = "并发同 tenant_key 只允许一个创建成功";
    Race race = race(6, () -> tenants.create(key, TENANT_NAME, REASON, ACTOR, ROLE));
    assertEquals(1, race.success(), create);
    assertEquals(5, race.conflict(), CONFLICT_MSG);
    assertThrows(
        ConflictException.class,
        () -> tenants.create(key, TENANT_NAME, REASON, ACTOR, ROLE),
        CONFLICT_PATH);
  }

  @Test
  void catalogCreateRaceConvergesToConflict() {
    String key = "race-entry-cat";
    Race race =
        race(
            6,
            () ->
                catalog.create(
                    key,
                    "race-bot",
                    null,
                    new CatalogService.EntryInput("竞争条目", null, "PUBLIC", null, null, false),
                    REASON,
                    ACTOR,
                    ROLE));
    assertEquals(1, race.success(), "并发同 entry_key 只允许一个创建成功");
    assertEquals(5, race.conflict(), CONFLICT_MSG);
    assertThrows(
        ConflictException.class,
        () ->
            catalog.create(
                key,
                "race-bot",
                null,
                new CatalogService.EntryInput("竞争条目", null, "PUBLIC", null, null, false),
                REASON,
                ACTOR,
                ROLE),
        CONFLICT_PATH);
  }

  @Test
  void entitlementCreateRaceConvergesToConflict() {
    String key = "race-plan-ent";
    Race race =
        race(6, () -> entitlements.create(key, "竞争套餐", List.of(), List.of(), REASON, ACTOR, ROLE));
    assertEquals(1, race.success(), "并发同 plan_key 只允许一个创建成功");
    assertEquals(5, race.conflict(), CONFLICT_MSG);
    assertThrows(
        ConflictException.class,
        () -> entitlements.create(key, "竞争套餐", List.of(), List.of(), REASON, ACTOR, ROLE),
        CONFLICT_PATH);
  }

  @Test
  void policyCreateRaceConvergesToConflict() {
    String key = "race-policy-pkg";
    Race race =
        race(6, () -> policies.create(key, "kongming", "GLOBAL", null, null, REASON, ACTOR, ROLE));
    assertEquals(1, race.success(), "并发同 package_key 只允许一个创建成功");
    assertEquals(5, race.conflict(), CONFLICT_MSG);
    assertThrows(
        ConflictException.class,
        () -> policies.create(key, "kongming", "GLOBAL", null, null, REASON, ACTOR, ROLE),
        CONFLICT_PATH);
  }

  @Test
  void pricingUpsertRaceConvergesToSingleEntry() {
    String alias = "race-pricing-alias";
    PricingService.UpsertCommand cmd =
        new PricingService.UpsertCommand(
            "CNY", 1000L, 500L, 2000L, "Asia/Shanghai", List.of(), REASON, ACTOR, ROLE);
    Race race =
        race(
            6,
            () -> {
              pricing.upsert(alias, cmd);
              return Boolean.TRUE;
            });
    assertEquals(6, race.success(), "upsert 语义下并发同 alias 全部成功(败方转更新)");
    assertEquals(0, race.conflict(), "upsert 不产生冲突拒绝");
    assertEquals(
        1,
        pricing.list().stream().filter(view -> view.alias().equals(alias)).count(),
        "并发 upsert 只落一条价目");
  }

  /** 竞争结果统计:success 为正常返回数,conflict 为 ConflictException 数。 */
  private record Race(int success, int conflict) {}

  /** 同一线程池内并发执行同一操作,统计成功与冲突次数;出现其他异常立即失败。 */
  private Race race(int threads, Callable<?> action) {
    CountDownLatch start = new CountDownLatch(1);
    AtomicInteger success = new AtomicInteger();
    AtomicInteger conflict = new AtomicInteger();
    AtomicReference<Exception> unexpected = new AtomicReference<>();
    List<Callable<Void>> tasks = new ArrayList<>();
    for (int i = 0; i < threads; i++) {
      tasks.add(() -> {
        try {
          start.await();
          action.call();
          success.incrementAndGet();
        } catch (ConflictException e) {
          conflict.incrementAndGet();
        } catch (Exception e) {
          unexpected.compareAndSet(null, e);
        }
        return null;
      });
    }
    try (var pool = Executors.newFixedThreadPool(threads)) {
      start.countDown(); // 放行全部线程,同时起跑制造竞争窗口。
      try {
        pool.invokeAll(tasks, 20, TimeUnit.SECONDS);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        throw new IllegalStateException("并发等待被中断", e);
      }
    }
    if (unexpected.get() != null) {
      throw new AssertionError("并发创建出现非冲突异常", unexpected.get());
    }
    return new Race(success.get(), conflict.get());
  }
}
