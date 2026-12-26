package com.longzhong.jinguan.wallet;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 按用户串行执行资金操作；外层事务存在时在提交/回滚完成后释放锁。
 *
 * <p>锁注册表用弱引用值缓存而非普通 Map:在用锁被执行线程的局部变量强引用,不会被回收; 长期空闲的用户锁随垃圾回收淘汰,避免 Map 随历史用户量无上界增长。禁止换成定时过期——
 * 持有中的锁若被过期驱逐,后续请求会建出新锁,两个线程同时进入临界区。
 */
@Component
class UserLockRegistry {

  /** 弱引用值:无强引用的空闲锁被 GC 后,Caffeine 自动移除对应条目。 */
  private final Cache<String, ReentrantLock> locks = Caffeine.newBuilder().weakValues().build();

  <T> T run(String subject, Supplier<T> work) {
    ReentrantLock lock = locks.get(subject, k -> new ReentrantLock());
    lock.lock();
    boolean deferred = false;
    try {
      if (TransactionSynchronizationManager.isActualTransactionActive()
          && TransactionSynchronizationManager.isSynchronizationActive()) {
        TransactionSynchronizationManager.registerSynchronization(
            new TransactionSynchronization() {
              @Override
              public void afterCompletion(int status) {
                lock.unlock();
              }
            });
        deferred = true;
      }
      return work.get();
    } finally {
      if (!deferred) {
        lock.unlock();
      }
    }
  }
}
