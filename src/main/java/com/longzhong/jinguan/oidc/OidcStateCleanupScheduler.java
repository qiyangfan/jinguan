package com.longzhong.jinguan.oidc;

import com.longzhong.jinguan.lease.LeaseService;
import java.time.Duration;
import java.time.Instant;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** 周期清理过期登录 state：登录中请求本就不可用，及时删除避免表无限增长。 */
@Component
@SuppressWarnings("PMD.DoNotUseThreads") // 调度任务以线程中断作为协作停止信号
class OidcStateCleanupScheduler {

  private static final String LEASE = "oidc-state-cleanup";

  private final OidcLoginStateRepository states;
  private final LeaseService leases;

  OidcStateCleanupScheduler(OidcLoginStateRepository states, LeaseService leases) {
    this.states = states;
    this.leases = leases;
  }

  @Scheduled(
      fixedDelayString = "${jinguan.oidc.state-cleanup-seconds:600}",
      initialDelayString = "${jinguan.oidc.state-cleanup-seconds:600}",
      timeUnit = java.util.concurrent.TimeUnit.SECONDS)
  @Transactional(rollbackFor = Exception.class)
  public void purgeExpiredStates() {
    leases.run(
        LEASE,
        Duration.ofMinutes(5),
        () -> {
          if (!Thread.currentThread().isInterrupted()) {
            states.deleteExpired(Instant.now());
          }
        });
  }
}
