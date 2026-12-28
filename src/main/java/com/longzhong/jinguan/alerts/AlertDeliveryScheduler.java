package com.longzhong.jinguan.alerts;

import com.longzhong.jinguan.lease.LeaseService;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** 告警投递任务:租约单实例,webhook 优先邮件兜底;遵守中断状态并按上限重试。 */
@SuppressWarnings("PMD.DoNotUseThreads")
@Component
public class AlertDeliveryScheduler {

  private static final String LEASE = "alert-delivery";
  private static final Logger log = LoggerFactory.getLogger(AlertDeliveryScheduler.class);

  private final AlertEventRepository repository;
  private final AlertProperties properties;
  private final LeaseService leases;
  private final TransactionTemplate transaction;

  /** 投递通道按优先级排列(见各通道 @Order):任一成功即送达,失败时按序兜底;启用判定与投递实现在通道内部。 */
  private final List<AlertChannel> channels;

  public AlertDeliveryScheduler(
      AlertEventRepository repository,
      List<AlertChannel> channels,
      AlertProperties properties,
      LeaseService leases,
      PlatformTransactionManager transactionManager) {
    this.repository = repository;
    this.channels = List.copyOf(channels);
    this.properties = properties;
    this.leases = leases;
    this.transaction = new TransactionTemplate(transactionManager);
  }

  /** 按租约批量投递待处理告警，并遵守任务线程的中断信号。 */
  @Scheduled(
      fixedDelayString = "${jinguan.alerts.delivery-interval-seconds:30}",
      initialDelayString = "${jinguan.alerts.delivery-initial-delay-seconds:15}",
      timeUnit = java.util.concurrent.TimeUnit.SECONDS)
  public void deliverPending() {
    leases.run(
        LEASE,
        Duration.ofMinutes(10),
        () -> {
          List<AlertEventEntity> pending =
              repository.findByStatusOrderByCreatedAtAsc(AlertStatus.PENDING, Limit.of(50));
          for (AlertEventEntity event : pending) {
            deliverOne(event.getId());
            if (Thread.currentThread().isInterrupted() || leases.currentRunLost()) {
              break;
            }
          }
        });
  }

  /** 单条投递:网络调用在事务外,状态更新各自独立提交。 */
  public void deliverOne(String id) {
    if (Thread.currentThread().isInterrupted() || leases.currentRunLost()) {
      return;
    }
    var event = repository.findById(id);
    if (event.isEmpty() || !AlertStatus.PENDING.equals(event.get().getStatus())) {
      return;
    }
    AlertEventEntity current = event.get();
    if (channels.stream().noneMatch(AlertChannel::enabled)) {
      if (leases.currentRunLost()) {
        return;
      }
      transaction.executeWithoutResult(status -> {
        if (leases.currentRunLost()) {
          return;
        }
        current.failImmediately("未配置告警投递通道(webhook/email)");
        repository.save(current);
      });
      return;
    }
    List<String> failedChannels = new ArrayList<>(channels.size());
    if (deliverThroughFallbackChannels(current, failedChannels)) {
      return;
    }
    if (leases.currentRunLost()) {
      return;
    }
    String failedChannelSummary = String.join(",", failedChannels);
    log.warn(
        "告警投递失败 id={} type={} channels={}",
        current.getId(),
        current.getType(),
        failedChannelSummary);
    transaction.executeWithoutResult(status -> {
      if (leases.currentRunLost()) {
        return;
      }
      repository
          .findByIdForUpdate(id)
          .filter(pendingEvent -> AlertStatus.PENDING.equals(pendingEvent.getStatus()))
          .ifPresent(pendingEvent -> {
            pendingEvent.markAttemptFailed(failedChannelSummary, properties.maxAttempts());
            repository.save(pendingEvent);
          });
    });
  }

  /** 按优先级依次尝试启用通道,任一成功即标记送达;全部失败进入重试。 */
  private boolean deliverThroughFallbackChannels(
      AlertEventEntity event, List<String> failedChannels) {
    for (AlertChannel channel : channels) {
      if (Thread.currentThread().isInterrupted() || leases.currentRunLost()) {
        return false;
      }
      if (!channel.enabled()) {
        continue;
      }
      if (tryDeliver(channel, event, failedChannels)) {
        if (!failedChannels.isEmpty()) {
          log.warn(
              "告警通道投递失败 id={} type={} channels={}，后续通道已送达",
              event.getId(),
              event.getType(),
              String.join(",", failedChannels));
        }
        markDelivered(event.getId());
        return true;
      }
    }
    return false;
  }

  /** 记录失败通道并返回本通道是否成功送达。 */
  private boolean tryDeliver(
      AlertChannel channel, AlertEventEntity event, List<String> failedChannels) {
    try {
      channel.deliver(event);
      return true;
    } catch (InterruptedException e) {
      failedChannels.add(channel.name());
      Thread.currentThread().interrupt();
      return false;
    } catch (Exception e) {
      failedChannels.add(channel.name());
      return false;
    }
  }

  private void markDelivered(String id) {
    if (leases.currentRunLost()) {
      return;
    }
    transaction.executeWithoutResult(status -> {
      if (leases.currentRunLost()) {
        return;
      }
      repository
          .findByIdForUpdate(id)
          .filter(pendingEvent -> AlertStatus.PENDING.equals(pendingEvent.getStatus()))
          .ifPresent(pendingEvent -> {
            pendingEvent.markDelivered();
            repository.save(pendingEvent);
          });
    });
  }

  /** 投递通道抽象:新增通道实现本接口并以更高优先级排在 channels 列表前部。 */
  interface AlertChannel {

    /** 通道名(失败清单与日志用)。 */
    String name();

    /** 通道是否已配置可用。 */
    boolean enabled();

    /** 投递一条告警;失败抛异常由调度器记录。 */
    void deliver(AlertEventEntity event) throws Exception;
  }
}
