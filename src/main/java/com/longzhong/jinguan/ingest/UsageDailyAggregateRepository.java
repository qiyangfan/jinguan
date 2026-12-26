package com.longzhong.jinguan.ingest;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** 用量日聚合仓储。 */
public interface UsageDailyAggregateRepository
    extends JpaRepository<UsageDailyAggregateEntity, String> {

  @SuppressWarnings("PMD.UseObjectForClearerAPI") // Spring Data 派生查询按字段命名,拆对象会破坏派生规则
  Optional<UsageDailyAggregateEntity> findBySourceAndTenantKeyAndSubjectAndModelAndMetricAndDay(
      String source, String tenantKey, String subject, String model, String metric, LocalDate day);

  /**
   * 按日期范围与维度过滤查询聚合,过滤与行数上限全部在数据库层完成,禁止内存过滤。
   *
   * <p>固定 JPQL 以 {@code :param IS NULL OR} 形态支持条件过滤;维度参数由服务层先归一化 (空白串归一为 null),SQL 空串不等于 NULL
   * 的语义差异不外泄。
   */
  @Query(
      """
      SELECT a FROM UsageDailyAggregateEntity a
      WHERE a.day BETWEEN :from AND :to
        AND (:source IS NULL OR a.source = :source)
        AND (:tenant IS NULL OR a.tenantKey = :tenant)
        AND (:subject IS NULL OR a.subject = :subject)
        AND (:model IS NULL OR a.model = :model)
      ORDER BY a.day ASC, a.source ASC, a.tenantKey ASC, a.subject ASC, a.model ASC, a.metric ASC
      """)
  @SuppressWarnings("PMD.UseObjectForClearerAPI") // 固定 JPQL 绑定具名参数,拆对象会破坏 @Param 绑定
  List<UsageDailyAggregateEntity> queryFiltered(
      @Param("from") LocalDate from,
      @Param("to") LocalDate to,
      @Param("source") String source,
      @Param("tenant") String tenant,
      @Param("subject") String subject,
      @Param("model") String model,
      Limit limit);
}
