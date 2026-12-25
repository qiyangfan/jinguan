package com.longzhong.jinguan.user;

import com.longzhong.jinguan.lease.LeaseService;
import java.time.Duration;
import java.time.Instant;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** 周期删除已过期 refresh 会话行：过期票不可用，保留只会让表无限增长。 */
@Component
class RefreshSessionCleanupScheduler {

  private static final String LEASE = "refresh-session-cleanup";

  private final RefreshSessionRepository sessions;
  private final LeaseService leases;

  RefreshSessionCleanupScheduler(RefreshSessionRepository sessions, LeaseService leases) {
    this.sessions = sessions;
    this.leases = leases;
  }

  @Scheduled(
      fixedDelayString = "${jinguan.security.refresh-cleanup-seconds:3600}",
      initialDelayString = "${jinguan.security.refresh-cleanup-seconds:3600}",
      timeUnit = java.util.concurrent.TimeUnit.SECONDS)
  @Transactional
  public void purgeExpiredSessions() {
    leases.run(LEASE, Duration.ofMinutes(5), () -> sessions.deleteExpired(Instant.now()));
  }
}
