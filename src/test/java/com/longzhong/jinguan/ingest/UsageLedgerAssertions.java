package com.longzhong.jinguan.ingest;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.longzhong.jinguan.wallet.LedgerEntryRepository;

final class UsageLedgerAssertions {

  private UsageLedgerAssertions() {}

  /** 校验用量分录的归属、扣款金额、账本原因和备注。 */
  static void assertUsageEntry(
      LedgerEntryRepository ledger,
      String usageId,
      String subject,
      long amountCredits,
      String note) {
    var entry = ledger.findByRefId("usage:" + usageId).orElseThrow();
    assertAll(
        "用量账本分录 " + usageId,
        () -> assertEquals(subject, entry.getSubject(), "账本归属与用量固定归属一致"),
        () -> assertEquals(-amountCredits, entry.getAmountCredits(), "账本记录实际扣款金额"),
        () -> assertEquals("USAGE", entry.getReason(), "账本原因是用量扣款"),
        () -> assertEquals(note, entry.getNote(), "账本备注保持调用方提供的文本"));
  }
}
