package com.longzhong.jinguan.wallet;

import java.time.Instant;
import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

/** 账本流水的对外视图:字段与 LedgerEntryEntity 序列化形态逐一对齐(id/金额序列化为字符串), 控制器不再直出 JPA 实体,内部字段演进不外泄。 */
public record LedgerEntryView(
    @JsonSerialize(using = ToStringSerializer.class) Long id,
    String subject,
    @JsonSerialize(using = ToStringSerializer.class) long amountCredits,
    String reason,
    String refId,
    String note,
    String operatorSubject,
    Instant createdAt) {

  /** 从分录实体装配视图;字段集即对外契约,新增实体字段须显式评估是否外泄。 */
  public static LedgerEntryView of(LedgerEntryEntity entry) {
    return new LedgerEntryView(
        entry.getId(),
        entry.getSubject(),
        entry.getAmountCredits(),
        entry.getReason(),
        entry.getRefId(),
        entry.getNote(),
        entry.getOperatorSubject(),
        entry.getCreatedAt());
  }
}
