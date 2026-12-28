package com.longzhong.jinguan.saga;

import jakarta.persistence.criteria.Predicate;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** 流程仓储。 */
public interface ControlSagaRepository
    extends JpaRepository<ControlSagaEntity, String>, JpaSpecificationExecutor<ControlSagaEntity> {

  Optional<ControlSagaEntity> findByIdempotencyKey(String idempotencyKey);

  List<ControlSagaEntity> findByStatusInOrderByUpdatedAtAsc(List<String> statuses, Limit limit);

  List<ControlSagaEntity> findByStatusInAndUpdatedAtBefore(List<String> statuses, Instant cutoff);

  List<ControlSagaEntity> findByStatusAndClosedAtBefore(String status, Instant cutoff);

  /** 批量查询上下文包含任一命令 ID 的流程。 */
  default List<ControlSagaEntity> findContextReferencing(Collection<String> commandIds) {
    if (commandIds.isEmpty()) {
      return List.of();
    }
    return findAll((root, query, builder) -> {
      var context = root.<String>get("contextJson");
      Predicate[] matches =
          commandIds.stream()
              .map(id -> builder.like(context, "%" + escapeLike(id) + "%", '\\'))
              .toArray(Predicate[]::new);
      return builder.or(matches);
    });
  }

  private static String escapeLike(String value) {
    return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
  }

  List<ControlSagaEntity> findAllByOrderByCreatedAtDesc(Limit limit);
}
