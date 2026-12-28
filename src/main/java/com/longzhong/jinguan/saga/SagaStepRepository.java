package com.longzhong.jinguan.saga;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** 流程步骤仓储。 */
public interface SagaStepRepository extends JpaRepository<SagaStepEntity, String> {

  List<SagaStepEntity> findBySagaIdOrderBySeqAsc(String sagaId);

  void deleteBySagaId(String sagaId);

  /** 命令保留期清理前检查:批量返回仍被步骤引用的命令 ID。 */
  @Query("select distinct s.commandId from SagaStepEntity s where s.commandId in :commandIds")
  List<String> findReferencedCommandIds(@Param("commandIds") Collection<String> commandIds);
}
