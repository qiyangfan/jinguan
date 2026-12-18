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
  private static final String PENDING = "PENDING";
  private static final Logger log = LoggerFactory.getLogger(AlertDeliveryScheduler.class);

  private final AlertEventRepository repository;
  private final WebhookAlertChannel webhook;
  private final EmailAlertChannel email;
  private final AlertProperties properties;
  private final LeaseService leases;
  private final TransactionTemplate transaction;

  public AlertDeliveryScheduler(
      AlertEventRepository repository,
      WebhookAlertChannel webhook,
      EmailAlertChannel email,
      AlertProperties properties,
      LeaseService leases,
      PlatformTransactionManager transactionManager) {
    this.repository = repository;
    this.webhook = webhook;
    this.email = email;
    this.properties = properties;
    this.leases = leases;
    this.transaction = new TransactionTemplate(transactionManager);
  }

  /** 按租约批量投递待处理告警，并遵守任务线程的中断信号。 */
  @Scheduled(
      fixedDelayString = "${jinguan.alerts.delivery-interval-seconds:30}000",
      initialDelayString = "${jinguan.alerts.delivery-initial-delay-seconds:15}000")
  public void deliverPending() {
    if (!leases.tryAcquire(LEASE, Duration.ofMinutes(10))) {
      return;
    }
    try {
      List<AlertEventEntity> pending =
          repository.findByStatusOrderByCreatedAtAsc(PENDING, Limit.of(50));
      for (AlertEventEntity event : pending) {
        deliverOne(event.getId());
        if (Thread.currentThread().isInterrupted()) {
          break;
        }
      }
    } finally {
      leases.release(LEASE);
    }
  }

  /** 单条投递:网络调用在事务外,状态更新各自独立提交。 */
  public void deliverOne(String id) {
    if (Thread.currentThread().isInterrupted()) {
      return;
    }
    var event = repository.findById(id);
    if (event.isEmpty() || !PENDING.equals(event.get().getStatus())) {
      return;
    }
    AlertEventEntity current = event.get();
    if (!webhook.enabled() && !email.enabled()) {
      transaction.executeWithoutResult(
          status -> {
            current.failImmediately("未配置告警投递通道(webhook/email)");
            repository.save(current);
          });
      return;
    }
    List<String> failedChannels = new ArrayList<>(2);
    if (deliverThroughFallbackChannels(current, failedChannels)) {
      return;
    }
    String failedChannelSummary = String.join(",", failedChannels);
    log.warn(
        "告警投递失败 id={} type={} channels={}",
        current.getId(),
        current.getType(),
        failedChannelSummary);
    transaction.executeWithoutResult(
        status -> {
          repository
              .findByIdForUpdate(id)
              .filter(pendingEvent -> PENDING.equals(pendingEvent.getStatus()))
              .ifPresent(
                  pendingEvent -> {
                    pendingEvent.markAttemptFailed(failedChannelSummary, properties.maxAttempts());
                    repository.save(pendingEvent);
                  });
        });
  }

  /** 按优先级尝试启用通道，并在任一通道成功后标记送达。 */
  private boolean deliverThroughFallbackChannels(
      AlertEventEntity event, List<String> failedChannels) {
    if (webhook.enabled() && tryDeliver(webhook::deliver, event, "webhook", failedChannels)) {
      markDelivered(event.getId());
      return true;
    }
    if (!email.enabled() || Thread.currentThread().isInterrupted()) {
      return false;
    }
    if (!tryDeliver(email::deliver, event, "email", failedChannels)) {
      return false;
    }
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

  /** 记录失败通道并返回本通道是否成功送达。 */
  private boolean tryDeliver(
      ChannelDelivery delivery,
      AlertEventEntity event,
      String channelName,
      List<String> failedChannels) {
    try {
      delivery.deliver(event);
      return true;
    } catch (InterruptedException e) {
      failedChannels.add(channelName);
      Thread.currentThread().interrupt();
      return false;
    } catch (Exception e) {
      failedChannels.add(channelName);
      return false;
    }
  }

  private void markDelivered(String id) {
    transaction.executeWithoutResult(
        status -> {
          repository
              .findByIdForUpdate(id)
              .filter(pendingEvent -> PENDING.equals(pendingEvent.getStatus()))
              .ifPresent(
                  pendingEvent -> {
                    pendingEvent.markDelivered();
                    repository.save(pendingEvent);
                  });
        });
  }

  @FunctionalInterface
  private interface ChannelDelivery {
    void deliver(AlertEventEntity event) throws Exception;
  }
}
