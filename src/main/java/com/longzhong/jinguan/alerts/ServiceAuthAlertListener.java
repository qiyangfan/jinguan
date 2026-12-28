package com.longzhong.jinguan.alerts;

import com.longzhong.jinguan.serviceidentity.ServiceAuthRejectedEvent;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** 将服务身份拒绝转成告警,告警故障不能改变认证响应。 */
@Component
public class ServiceAuthAlertListener {

  private static final Logger log = LoggerFactory.getLogger(ServiceAuthAlertListener.class);

  private final AlertService alerts;

  public ServiceAuthAlertListener(AlertService alerts) {
    this.alerts = alerts;
  }

  @EventListener
  public void onRejected(ServiceAuthRejectedEvent event) {
    String subject =
        event.serviceId() == null || event.serviceId().isBlank() ? "unknown" : event.serviceId();
    try {
      alerts.raise(
          AlertTypes.AUTH_FAILURE,
          "WARNING",
          "service-auth",
          null,
          event.serviceId(),
          "auth:" + subject + ":" + event.reason(),
          Map.of("reason", event.reason(), "scope", event.scope() == null ? "" : event.scope()),
          "docs/service-identity-runbook.md");
    } catch (RuntimeException e) {
      log.error("记录服务身份拒绝告警失败 service={} reason={}", subject, event.reason(), e);
    }
  }
}
