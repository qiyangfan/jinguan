package com.longzhong.jinguan.lease;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.DependsOn;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

/** 租约续期使用独立调度器，避免被正在执行的业务定时任务占住线程。 */
@Configuration(proxyBeanMethods = false)
public class LeaseRenewalConfiguration {

  @Bean(destroyMethod = "shutdown")
  @DependsOn("entityManagerFactory")
  public ThreadPoolTaskScheduler leaseRenewalTaskScheduler() {
    ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
    scheduler.setPoolSize(2);
    scheduler.setThreadNamePrefix("lease-renewal-");
    scheduler.setRemoveOnCancelPolicy(true);
    scheduler.setWaitForTasksToCompleteOnShutdown(true);
    scheduler.setAwaitTerminationSeconds(5);
    return scheduler;
  }
}
