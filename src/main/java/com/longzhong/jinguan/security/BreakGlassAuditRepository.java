package com.longzhong.jinguan.security;

import java.time.Instant;
import org.springframework.data.jpa.repository.JpaRepository;

/** break-glass 审计仓储。 */
public interface BreakGlassAuditRepository extends JpaRepository<BreakGlassAudit, Long> {

  /** 保留期清理:删除早于 cutoff 的签发记录(仅保留期任务调用)。 */
  long deleteByIssuedAtBefore(Instant cutoff);
}
