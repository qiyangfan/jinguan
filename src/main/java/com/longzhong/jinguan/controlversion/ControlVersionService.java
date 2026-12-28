package com.longzhong.jinguan.controlversion;

import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 控制快照版本:写操作与其版本递增同事务提交,回滚则不消耗版本。 */
@Service
public class ControlVersionService {

  static final String SNAPSHOT_SCOPE = "snapshot";

  private final ControlVersionRepository versions;

  public ControlVersionService(ControlVersionRepository versions) {
    this.versions = versions;
  }

  /** 在当前事务内递增快照版本并返回新值。 */
  @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
  public long bump() {
    ControlVersionEntity row =
        versions
            .findWithLockById(SNAPSHOT_SCOPE)
            .orElseThrow(() -> new IllegalStateException("控制快照版本水位缺失"));
    row.increment(Instant.now());
    return versions.save(row).getVersion();
  }

  @Transactional(readOnly = true, rollbackFor = Exception.class)
  public long current() {
    return currentRow().getVersion();
  }

  /** 与版本同源固化的观察时间;同版本多次拉取保持一致。 */
  @Transactional(readOnly = true, rollbackFor = Exception.class)
  public Instant observedAt() {
    Instant observedAt = currentRow().getObservedAt();
    return observedAt == null ? Instant.EPOCH : observedAt;
  }

  private ControlVersionEntity currentRow() {
    return versions
        .findById(SNAPSHOT_SCOPE)
        .orElseThrow(() -> new IllegalStateException("控制快照版本水位缺失"));
  }
}
