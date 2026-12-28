package com.longzhong.jinguan.lease;

import java.lang.management.ManagementFactory;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.ReentrantLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** 调度器租约:每个进程持有唯一 owner,任务执行前先获取租约,过期可被其他实例抢占。 */
@Service
@SuppressWarnings("PMD.DoNotUseThreads") // 调度任务以线程中断作为协作停止信号
public class LeaseService {

  private static final Logger log = LoggerFactory.getLogger(LeaseService.class);
  private static final ThreadLocal<RunState> CURRENT_RUN = new ThreadLocal<>();

  private final SchedulerLeaseRepository leases;
  private final TransactionTemplate requiresNew;
  private final TaskScheduler renewalScheduler;
  private final String owner;

  public LeaseService(
      SchedulerLeaseRepository leases,
      PlatformTransactionManager transactionManager,
      @Qualifier("leaseRenewalTaskScheduler") TaskScheduler renewalScheduler) {
    this.leases = leases;
    this.requiresNew = new TransactionTemplate(transactionManager);
    this.requiresNew.setPropagationBehavior(TransactionTemplate.PROPAGATION_REQUIRES_NEW);
    this.renewalScheduler = renewalScheduler;
    this.owner = hostOwner();
  }

  /** 尝试获取或续租;返回是否持有。 */
  public boolean tryAcquire(String name, Duration ttl) {
    Boolean acquired =
        requiresNew.execute(status -> {
          Instant now = Instant.now();
          Instant until = now.plus(ttl);
          var existing = leases.findWithLockByName(name);
          if (existing.isEmpty()) {
            leases.save(SchedulerLeaseEntity.held(name, owner, until));
            return true;
          }
          var lease = existing.get();
          if (!owner.equals(lease.getOwner()) && lease.getExpiresAt().isAfter(now)) {
            return false;
          }
          lease.takeOver(owner, until);
          leases.save(lease);
          return true;
        });
    return Boolean.TRUE.equals(acquired);
  }

  /** 释放租约(仅当仍由本进程持有)。 */
  public void release(String name) {
    requiresNew.executeWithoutResult(status ->
        leases
            .findWithLockByName(name)
            .filter(lease -> owner.equals(lease.getOwner()))
            .ifPresent(lease -> lease.takeOver("released", Instant.EPOCH)));
  }

  /** 当前线程是否正在执行已失去租约的调度任务；用于在外部调用返回后阻止旧持有者继续写入。 非租约任务线程返回 false。 */
  public boolean currentRunLost() {
    RunState state = CURRENT_RUN.get();
    return state != null && state.lost.get();
  }

  /** 调度器骨架:抢到租约才执行,finally 必释放;未抢到静默跳过(另一实例在跑)。 */
  public void run(String name, Duration ttl, Runnable work) {
    if (!tryAcquire(name, ttl)) {
      return;
    }
    long renewalIntervalMillis = Math.max(ttl.toMillis() / 3L, 1L);
    AtomicBoolean stopping = new AtomicBoolean();
    RunState state = new RunState();
    ReentrantLock renewalLock = new ReentrantLock();
    FutureTask<Void> runningTask = new FutureTask<>(work, null);
    ScheduledFuture<?> renewal;
    try {
      renewal =
          renewalScheduler.scheduleAtFixedRate(
              () -> renew(name, ttl, stopping, state, renewalLock, runningTask),
              Instant.now().plusMillis(renewalIntervalMillis),
              Duration.ofMillis(renewalIntervalMillis));
    } catch (RuntimeException e) {
      release(name);
      throw e;
    }
    RunState previous = CURRENT_RUN.get();
    CURRENT_RUN.set(state);
    try {
      runningTask.run();
      await(runningTask, state);
    } finally {
      renewalLock.lock();
      try {
        stopping.set(true);
        renewal.cancel(false);
        if (!runningTask.isDone()) {
          runningTask.cancel(true);
        }
        release(name);
      } finally {
        renewalLock.unlock();
      }
      if (previous == null) {
        CURRENT_RUN.remove();
      } else {
        CURRENT_RUN.set(previous);
      }
      if (state.lost.get()) {
        Thread.interrupted();
      }
    }
  }

  private void renew(
      String name,
      Duration ttl,
      AtomicBoolean stopping,
      RunState state,
      ReentrantLock renewalLock,
      FutureTask<Void> runningTask) {
    renewalLock.lock();
    try {
      if (stopping.get()) {
        return;
      }
      if (!tryAcquire(name, ttl)) {
        state.lost.set(true);
        log.warn("scheduler lease lost name={}", name);
        runningTask.cancel(true);
      }
    } catch (RuntimeException e) {
      log.warn(
          "scheduler lease renewal failed name={} type={}", name, e.getClass().getSimpleName());
      state.lost.set(true);
      runningTask.cancel(true);
    } finally {
      renewalLock.unlock();
    }
  }

  private static final class RunState {

    private final AtomicBoolean lost = new AtomicBoolean();
  }

  private void await(FutureTask<Void> task, RunState state) {
    RuntimeException taskFailure = null;
    try {
      task.get();
    } catch (InterruptedException e) {
      task.cancel(true);
      throw new IllegalStateException("等待调度器任务时被中断", e);
    } catch (CancellationException e) {
      taskFailure = cancellationFailure(e, state.lost.get());
    } catch (ExecutionException e) {
      taskFailure = taskFailure(e.getCause());
    }
    if (taskFailure != null) {
      throw taskFailure;
    }
    if (state.lost.get()) {
      throw new IllegalStateException("调度器租约失效,任务无法继续独占执行");
    }
  }

  private static RuntimeException cancellationFailure(
      CancellationException failure, boolean leaseLost) {
    return leaseLost ? new IllegalStateException("调度器租约失效,任务已停止", failure) : failure;
  }

  private static RuntimeException taskFailure(Throwable cause) {
    if (cause instanceof RuntimeException runtimeException) {
      return runtimeException;
    }
    if (cause instanceof Error error) {
      throw error;
    }
    return new IllegalStateException("调度器任务执行失败", cause);
  }

  public String ownerId() {
    return owner;
  }

  private static String hostOwner() {
    String host;
    try {
      host = java.net.InetAddress.getLocalHost().getHostName();
    } catch (java.net.UnknownHostException e) {
      host = "unknown";
    }
    String pid = ManagementFactory.getRuntimeMXBean().getName();
    return host + ":" + pid + ":" + UUID.randomUUID().toString().substring(0, 8);
  }
}
