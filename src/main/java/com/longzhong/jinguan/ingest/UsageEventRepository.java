package com.longzhong.jinguan.ingest;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** 用量事件仓储。 */
public interface UsageEventRepository extends JpaRepository<UsageEventEntity, String> {

  boolean existsBySourceAndEventIdAndMetric(String source, String eventId, String metric);

  List<UsageEventEntity> findByAggregatedAtIsNullOrderByOccurredAtAsc(Limit limit);

  List<UsageEventEntity> findByAggregatedAtIsNotNullAndOccurredAtBefore(Instant cutoff);

  /**
   * 批量删除早于 cutoff 且已聚合的事件,按主键分批以避免大事务与长锁;返回删除行数。 清理路径不用
   * 全量载入实体的派生删除:原始事件行数随保留期线性增长,载入内存再逐行删会放大内存与锁占用。
   */
  @Modifying
  @Query(
      "DELETE FROM UsageEventEntity e WHERE e.occurredAt < :cutoff AND e.aggregatedAt IS NOT NULL")
  int deleteAggregatedBefore(@Param("cutoff") Instant cutoff);

  List<UsageEventEntity> findAllByOrderByOccurredAtDesc(Limit limit);

  Optional<UsageEventEntity> findFirstByOrderByOccurredAtDesc();
}
