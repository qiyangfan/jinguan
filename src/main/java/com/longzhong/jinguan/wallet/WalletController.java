package com.longzhong.jinguan.wallet;

import com.longzhong.jinguan.audit.AuditActions;
import com.longzhong.jinguan.audit.AuditActor;
import com.longzhong.jinguan.audit.AuditRecorder;
import com.longzhong.jinguan.audit.AuditResults;
import com.longzhong.jinguan.common.LedgerRefs;
import com.longzhong.jinguan.security.LoginUser;
import jakarta.validation.constraints.Positive;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 钱包余额、流水与管理员手工入账接口。 */
@RestController
@RequestMapping("/wallet")
@Validated
public class WalletController {

  private static final String WALLET_TARGET = "ledger-entry";

  private final WalletService wallet;
  private final AuditRecorder recorder;

  public WalletController(WalletService wallet, AuditRecorder recorder) {
    this.wallet = wallet;
    this.recorder = recorder;
  }

  /** 入账请求体；refId 幂等键由调用方提供。 */
  public record CreditRequest(
      @jakarta.validation.constraints.NotBlank String subject,
      @Positive long amountCredits,
      String refId,
      String note) {}

  /** 扣账请求体；refId 幂等键由调用方提供。 */
  public record DebitRequest(
      @jakarta.validation.constraints.NotBlank String subject,
      @Positive long amountCredits,
      String refId,
      String note) {}

  /** 当前用户余额，单位为 credit（1 credit = 本币 10⁻⁹）。 */
  @GetMapping("/balance")
  public Map<String, Object> balance(@AuthenticationPrincipal LoginUser user) {
    return Map.of(
        "subject",
        String.valueOf(user.subject()),
        "balanceCredits",
        String.valueOf(wallet.balance(user.subject())));
  }

  /** 查询当前用户账本流水。 */
  @GetMapping("/entries")
  public List<LedgerEntryView> entries(
      @AuthenticationPrincipal LoginUser user,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return wallet.history(user.subject(), page, size).stream().map(LedgerEntryView::of).toList();
  }

  /**
   * 管理员手工入账并记录操作人。
   *
   * <p>审计口径——账本即审计:分录本身已落操作人/原因/备注(refId 可追溯),此处控制审计是给 管理台查询用的补充记录,与分录写入不在同一事务;极端情况下审计行可能缺失,但分录完整
   * 可追,以 ledger_entries 为准。参见 AGENTS.md 账本纪律。
   */
  @PostMapping("/admin/credit")
  @PreAuthorize("hasRole('ADMIN')")
  public ResponseEntity<Map<String, Object>> credit(
      @RequestBody @Validated CreditRequest req, @AuthenticationPrincipal LoginUser admin) {
    String refId = LedgerRefs.forManualTopup(req.refId());
    LedgerEntryEntity entry =
        wallet
            .credit(
                req.subject(),
                req.amountCredits(),
                WalletService.REASON_MANUAL_TOPUP,
                refId,
                req.note(),
                admin.subject())
            .entry();
    recorder.record(
        AuditActor.user(admin.subject(), admin.role()),
        AuditActions.WALLET_CREDIT,
        WALLET_TARGET,
        refId,
        null,
        req.note(),
        manualSummary(req.subject(), req.amountCredits(), entry),
        AuditResults.SUCCESS);
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(
            Map.of(
                "refId",
                entry.getRefId(),
                "balanceCredits",
                String.valueOf(wallet.balance(req.subject()))));
  }

  /** 管理员调账扣减，同样受余额与幂等约束；审计口径同 credit(账本即审计,控制审计为补充记录)。 */
  @PostMapping("/admin/debit")
  @PreAuthorize("hasRole('ADMIN')")
  public ResponseEntity<Map<String, Object>> debit(
      @RequestBody @Validated DebitRequest req, @AuthenticationPrincipal LoginUser admin) {
    String refId = LedgerRefs.forManualAdjust(req.refId());
    LedgerEntryEntity entry =
        wallet
            .debit(
                req.subject(),
                req.amountCredits(),
                WalletService.REASON_MANUAL_ADJUST,
                refId,
                req.note(),
                admin.subject())
            .entry();
    recorder.record(
        AuditActor.user(admin.subject(), admin.role()),
        AuditActions.WALLET_DEBIT,
        WALLET_TARGET,
        refId,
        null,
        req.note(),
        manualSummary(req.subject(), -req.amountCredits(), entry),
        AuditResults.SUCCESS);
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(
            Map.of(
                "refId",
                entry.getRefId(),
                "balanceCredits",
                String.valueOf(wallet.balance(req.subject()))));
  }

  /** 手工操作的审计摘要:主体、金额与操作人。 */
  private Map<String, Object> manualSummary(
      String subject, long signedAmountCredits, LedgerEntryEntity entry) {
    return Map.of(
        "subject", subject,
        "amountCredits", String.valueOf(signedAmountCredits),
        "operator", String.valueOf(entry.getOperatorSubject()));
  }
}
