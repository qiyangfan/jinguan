package com.longzhong.jinguan.ingest;

import com.longzhong.jinguan.lease.LeaseService;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 用量聚合与原始事件保留清理;租约单实例执行。 */
@Component
public class UsageAggregationScheduler {

  private static final String AGGREGATE_LEASE = "usage-aggregation";
  private static final String RETENTION_LEASE = "usage-raw-retention";

  private final UsageMaintenanceService usageMaintenance;
  private final LeaseService leases;
  private final int retentionDays;

  public UsageAggregationScheduler(
      UsageMaintenanceService usageMaintenance,
      LeaseService leases,
      @Value("${jinguan.usage.raw-retention-days:90}") int retentionDays) {
    this.usageMaintenance = usageMaintenance;
    this.leases = leases;
    this.retentionDays = retentionDays;
  }

  @Scheduled(
      fixedDelayString = "${jinguan.usage.aggregate-interval-seconds:60}",
      initialDelayString = "${jinguan.usage.aggregate-initial-delay-seconds:60}",
      timeUnit = java.util.concurrent.TimeUnit.SECONDS)
  public void aggregate() {
    leases.run(AGGREGATE_LEASE, Duration.ofMinutes(5), usageMaintenance::aggregatePending);
  }

  @Scheduled(
      fixedDelayString = "${jinguan.usage.cleanup-interval-seconds:3600}",
      initialDelayString = "${jinguan.usage.cleanup-initial-delay-seconds:300}",
      timeUnit = java.util.concurrent.TimeUnit.SECONDS)
  public void purgeRaw() {
    leases.run(
        RETENTION_LEASE,
        Duration.ofMinutes(30),
        () ->
            usageMaintenance.purgeAggregated(Instant.now().minus(retentionDays, ChronoUnit.DAYS)));
  }
}
