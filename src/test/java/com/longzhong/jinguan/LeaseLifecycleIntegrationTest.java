package com.longzhong.jinguan;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.longzhong.jinguan.lease.LeaseService;
import com.longzhong.jinguan.lease.SchedulerLeaseRepository;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.PlatformTransactionManager;

/** 调度器租约续期、过期接管与丢失租约后的任务停止。 */
@org.springframework.boot.test.context.SpringBootTest
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@TestPropertySource(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:jinguan-control-ratelimit;MODE=PostgreSQL;"
          + "DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "jinguan.service-auth.local-token=test-service-token",
      "jinguan.alerts.operational-token=ops-token"
    })
@SuppressWarnings("PMD.DoNotUseThreads") // 租约续期与丢失必须用真实并发线程验证
class LeaseLifecycleIntegrationTest {

  @Autowired JdbcTemplate jdbc;
  @Autowired SchedulerLeaseRepository leaseRepository;
  @Autowired PlatformTransactionManager transactionManager;
  @Autowired LeaseService firstOwner;

  @Autowired
  @Qualifier("leaseRenewalTaskScheduler") TaskScheduler renewalScheduler;

  @Test
  void leaseAllowsSingleOwnerAndExpiresForTakeover() {
    LeaseService secondOwner = secondOwner();

    assertTrue(firstOwner.tryAcquire("test-lease", Duration.ofMinutes(5)), "首个持有者应取得租约");
    assertFalse(secondOwner.tryAcquire("test-lease", Duration.ofMinutes(5)), "第二个持有者应被拒绝");

    jdbc.update(
        "UPDATE scheduler_leases SET expires_at = ? WHERE name = 'test-lease'",
        Timestamp.from(Instant.now().minusSeconds(10)));

    assertTrue(secondOwner.tryAcquire("test-lease", Duration.ofMinutes(5)), "过期租约应可被抢占");
  }

  @Test
  void leaseIsRenewedWhileTaskRunsPastOriginalTtl() throws Exception {
    LeaseService secondOwner = secondOwner();
    CountDownLatch firstStarted = new CountDownLatch(1);
    CountDownLatch finishFirst = new CountDownLatch(1);
    AtomicBoolean secondRan = new AtomicBoolean();
    try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
      Future<?> firstTask =
          executor.submit(() ->
              firstOwner.run(
                  "long-lease-task",
                  Duration.ofMillis(180),
                  () -> {
                    firstStarted.countDown();
                    try {
                      if (!finishFirst.await(2, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("租约测试等待超时");
                      }
                    } catch (InterruptedException e) {
                      throw new IllegalStateException("租约测试等待被打断", e);
                    }
                  }));
      try {
        assertTrue(firstStarted.await(2, TimeUnit.SECONDS), "首个任务应开始运行");
        TimeUnit.MILLISECONDS.sleep(350);
        secondOwner.run("long-lease-task", Duration.ofMillis(180), () -> secondRan.set(true));
      } finally {
        finishFirst.countDown();
        firstTask.get(2, TimeUnit.SECONDS);
      }
    }

    assertFalse(secondRan.get(), "首个任务运行期间租约必须续期,第二实例不得接手");
  }

  @Test
  @SuppressWarnings("PMD.UnitTestContainsTooManyAsserts")
  void leaseLossStopsRunningTaskAfterAnotherOwnerTakesOver() throws Exception {
    LeaseService secondOwner = secondOwner();
    CountDownLatch taskStarted = new CountDownLatch(1);
    AtomicBoolean taskInterrupted = new AtomicBoolean();
    AtomicBoolean taskObservedLost = new AtomicBoolean();
    AtomicReference<RuntimeException> taskFailure = new AtomicReference<>();
    Duration ttl = Duration.ofMillis(1_500);
    try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
      final Future<?> ownerTask =
          executor.submit(() -> {
            try {
              firstOwner.run(
                  "lost-lease-task",
                  ttl,
                  () -> {
                    taskStarted.countDown();
                    try {
                      new CountDownLatch(1).await(5, TimeUnit.SECONDS);
                    } catch (InterruptedException e) {
                      taskInterrupted.set(true);
                      taskObservedLost.set(firstOwner.currentRunLost());
                    }
                  });
            } catch (RuntimeException e) {
              taskFailure.set(e);
            }
          });
      assertTrue(taskStarted.await(2, TimeUnit.SECONDS), "持有租约的任务应开始运行");
      Instant initialExpiry = readLeaseExpiry();
      Instant renewedExpiry = waitForRenewal(initialExpiry);
      assertTrue(
          initialExpiry != null && renewedExpiry != null && renewedExpiry.isAfter(initialExpiry),
          "首个续租应在等待期间完成");

      int expiredRows =
          jdbc.update(
              "UPDATE scheduler_leases SET expires_at = ? WHERE name = 'lost-lease-task'",
              Timestamp.from(Instant.now().minusSeconds(10)));
      Instant expiresAt = readLeaseExpiry();
      assertTrue(
          expiredRows == 1 && expiresAt != null && expiresAt.isBefore(Instant.now()),
          "测试应先把租约行设为过期");
      assertTrue(secondOwner.tryAcquire("lost-lease-task", ttl), "过期后第二实例应接管租约");
      ownerTask.get(2, TimeUnit.SECONDS);
      assertStopped(taskInterrupted, taskFailure);
      assertTrue(taskObservedLost.get(), "正在执行的任务应能识别租约已丢失并阻止后续写入");
      assertFalse(firstOwner.currentRunLost(), "任务结束后线程不应残留租约丢失状态");
    }
  }

  private void assertStopped(
      AtomicBoolean taskInterrupted, AtomicReference<RuntimeException> taskFailure) {
    assertTrue(taskInterrupted.get(), "丢失租约应中断正在执行的任务");
    assertTrue(taskFailure.get() instanceof IllegalStateException, "丢失租约应报告任务已停止");
  }

  private Instant waitForRenewal(Instant initialExpiry) throws InterruptedException {
    long renewalDeadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
    Instant renewedExpiry = initialExpiry;
    while (renewedExpiry != null
        && initialExpiry != null
        && !renewedExpiry.isAfter(initialExpiry)
        && System.nanoTime() < renewalDeadline) {
      TimeUnit.MILLISECONDS.sleep(10);
      renewedExpiry = readLeaseExpiry();
    }
    return renewedExpiry;
  }

  private LeaseService secondOwner() {
    return new LeaseService(leaseRepository, transactionManager, renewalScheduler);
  }

  private Instant readLeaseExpiry() {
    return jdbc.queryForObject(
        "SELECT expires_at FROM scheduler_leases WHERE name = 'lost-lease-task'",
        (resultSet, rowNumber) -> resultSet.getTimestamp(1).toInstant());
  }
}
