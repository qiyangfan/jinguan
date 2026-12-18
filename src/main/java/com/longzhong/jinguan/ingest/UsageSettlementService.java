package com.longzhong.jinguan.ingest;

import com.longzhong.jinguan.wallet.WalletService;
import org.springframework.stereotype.Service;

/** 用量扣费的统一入口，固定账本原因与幂等键。 */
@Service
public class UsageSettlementService {

  private final WalletService wallet;

  public UsageSettlementService(WalletService wallet) {
    this.wallet = wallet;
  }

  public WalletService.EntryResult debitUsage(
      String subject, long costCredits, String usageId, String note) {
    return wallet.debit(
        subject, costCredits, WalletService.REASON_USAGE, usageRefId(usageId), note, null);
  }

  static String usageRefId(String usageId) {
    return "usage:" + usageId;
  }
}
