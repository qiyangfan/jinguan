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

  /** 按主键取一批早于 cutoff 且已聚合的事件 ID，避免一次性删除形成大事务与长锁。 */
  @Query(
      "SELECT e.id FROM UsageEventEntity e"
          + " WHERE e.occurredAt < :cutoff AND e.aggregatedAt IS NOT NULL"
          + " ORDER BY e.id")
  List<String> findAggregatedIdsBefore(@Param("cutoff") Instant cutoff, Limit limit);

  /** 按主键删除一批已聚合事件；返回实际删除行数。 */
  @Modifying
  @Query("DELETE FROM UsageEventEntity e WHERE e.id IN :ids")
  int deleteByIdIn(@Param("ids") List<String> ids);

  List<UsageEventEntity> findAllByOrderByOccurredAtDesc(Limit limit);

  Optional<UsageEventEntity> findFirstByOrderByOccurredAtDesc();
}
