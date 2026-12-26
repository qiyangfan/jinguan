package com.longzhong.jinguan.alerts;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** 告警事件读写;投递任务只取 PENDING,列表供控制台查询。 */
public interface AlertEventRepository extends JpaRepository<AlertEventEntity, String> {

  boolean existsByDedupKeyAndCreatedAtAfter(String dedupKey, Instant after);

  List<AlertEventEntity> findByStatusOrderByCreatedAtAsc(String status, Limit limit);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select event from AlertEventEntity event where event.id = :id")
  Optional<AlertEventEntity> findByIdForUpdate(@Param("id") String id);

  List<AlertEventEntity> findAllByOrderByCreatedAtDesc(Limit limit);

  List<AlertEventEntity> findByStatusInAndCreatedAtBefore(
      Collection<String> statuses, Instant cutoff);
}
