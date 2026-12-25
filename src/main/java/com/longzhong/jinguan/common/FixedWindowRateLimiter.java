package com.longzhong.jinguan.common;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;

/** 固定窗口限流计数器:按桶键计数,窗口过期自动清理,容量上限防内存膨胀。 */
public final class FixedWindowRateLimiter {

  private static final long WINDOW_SECONDS = 60;

  private final Cache<String, AtomicLong> counters;

  public FixedWindowRateLimiter(int maxBuckets) {
    this.counters =
        Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofSeconds(WINDOW_SECONDS))
            .maximumSize(maxBuckets)
            .build();
  }

  /** 增加指定桶的请求计数并返回新值。 */
  public long increment(String bucket) {
    return counters.get(bucket, key -> new AtomicLong()).incrementAndGet();
  }

  /** 窗口长度(秒),供 Retry-After 响应头使用。 */
  public static long windowSeconds() {
    return WINDOW_SECONDS;
  }
}
