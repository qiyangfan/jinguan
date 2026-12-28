package com.longzhong.jinguan.projection;

import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** 投影缓存仓储。 */
public interface ServiceProjectionRepository
    extends JpaRepository<ServiceProjectionEntity, String> {

  List<ServiceProjectionEntity> findByFetchedAtBefore(Instant cutoff);

  /** 仅当库中版本不晚于本次拉取开始时间时更新,防止慢请求覆盖更新的缓存。 */
  @SuppressWarnings("PMD.UseObjectForClearerAPI") // 条件更新按列展开,避免为单次写入额外造包装对象
  @Modifying(clearAutomatically = true, flushAutomatically = true)
  @Query(
      "update ServiceProjectionEntity p set p.etag = :etag, p.version = :version, "
          + "p.observedAt = :observedAt, p.fetchedAt = :fetchedAt, p.payloadJson = :payloadJson "
          + "where p.serviceId = :serviceId and p.fetchedAt <= :attemptStartedAt")
  int updateIfNotNewer(
      @Param("serviceId") String serviceId,
      @Param("etag") String etag,
      @Param("version") String version,
      @Param("observedAt") Instant observedAt,
      @Param("fetchedAt") Instant fetchedAt,
      @Param("payloadJson") String payloadJson,
      @Param("attemptStartedAt") Instant attemptStartedAt);
}
