package com.longzhong.jinguan.pricing;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.longzhong.jinguan.audit.AuditActions;
import com.longzhong.jinguan.audit.AuditActor;
import com.longzhong.jinguan.audit.AuditRecorder;
import com.longzhong.jinguan.audit.AuditResults;
import com.longzhong.jinguan.common.ChangeReason;
import com.longzhong.jinguan.common.NotFoundException;
import com.longzhong.jinguan.controlversion.ControlVersionService;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.apache.commons.lang3.StringUtils;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/** 管理渠道价目并生成与 muniu 对齐的下发负载。 */
@Service
public class PricingService {

  private static final Pattern MULTIPLIER = Pattern.compile("^\\d+(\\.\\d{1,4})?$");
  private static final String TARGET = "pricing-entry";

  private final PricingEntryRepository entries;
  private final ControlVersionService versions;
  private final AuditRecorder recorder;
  private final ObjectMapper mapper;
  private final TransactionTemplate tx;
  private final TransactionTemplate requiresNew;

  public PricingService(
      PricingEntryRepository entries,
      ControlVersionService versions,
      AuditRecorder recorder,
      ObjectMapper mapper,
      PlatformTransactionManager transactionManager) {
    this.entries = entries;
    this.versions = versions;
    this.recorder = recorder;
    this.mapper = mapper;
    this.tx = new TransactionTemplate(transactionManager);
    this.requiresNew = new TransactionTemplate(transactionManager);
    this.requiresNew.setPropagationBehavior(TransactionTemplate.PROPAGATION_REQUIRES_NEW);
  }

  /** 分时段倍率窗口。 */
  public record TimeWindow(String window, String multiplier) {}

  /** 与 muniu PricingView 对齐的下发格式。 */
  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record PricingView(
      String alias,
      String source,
      String currency,
      @JsonProperty("input") String input,
      @JsonProperty("cached_input") String cachedInput,
      @JsonProperty("output") String output,
      String timezone,
      @JsonProperty("time_windows") List<TimeWindow> timeWindows,
      @JsonProperty("updated_at") Instant updatedAt) {}

  /** 价目新增/替换命令；reason 为审计必填变更原因。 */
  public record UpsertCommand(
      String currency,
      long inputCredits,
      long cachedInputCredits,
      long outputCredits,
      String timezone,
      List<TimeWindow> timeWindows,
      String reason,
      String actorSubject,
      String actorRole) {}

  /** 价目删除命令；reason 为审计必填变更原因。 */
  public record DeleteCommand(String reason, String actorSubject, String actorRole) {}

  /** 与 muniu 管理视图对齐的价目形态。 */
  public record PricingEnvelope(List<PricingView> pricing) {}

  /** 价目新增/替换;并发同 alias 由唯一索引兜底,败方在新事务按 upsert 语义转更新路径。 */
  public void upsert(String alias, UpsertCommand cmd) {
    String reason = ChangeReason.require(cmd.reason());
    validateMultiplier(cmd.timeWindows());
    String windowsJson = serialize(cmd.timeWindows());
    PricingEntryEntity.PricingDraft draft =
        new PricingEntryEntity.PricingDraft(
            cmd.currency(),
            cmd.inputCredits(),
            cmd.cachedInputCredits(),
            cmd.outputCredits(),
            cmd.timezone(),
            windowsJson);
    boolean outerTxActive = TransactionSynchronizationManager.isActualTransactionActive();
    try {
      tx.execute(status -> {
        String action;
        if (entries.existsById(alias)) {
          entries.findById(alias).orElseThrow().update(draft);
          action = AuditActions.PRICING_UPDATE;
        } else {
          entries.saveAndFlush(PricingEntryEntity.create(alias, draft));
          action = AuditActions.PRICING_CREATE;
        }
        recordUpsert(alias, cmd.actorSubject(), cmd.actorRole(), reason, action);
        return Boolean.TRUE;
      });
    } catch (DataIntegrityViolationException e) {
      if (outerTxActive) {
        throw e; // 外层事务已标记回滚,交由调用方重试。
      }
      // 并发同 alias:唯一索引兜底;胜方已建,转更新路径在独立事务完成。
      requiresNew.execute(status -> {
        entries
            .findById(alias)
            .orElseThrow(() -> new IllegalStateException("价目唯一键竞争但胜方缺失", e))
            .update(draft);
        recordUpsert(
            alias, cmd.actorSubject(), cmd.actorRole(), reason, AuditActions.PRICING_UPDATE);
        return Boolean.TRUE;
      });
    }
  }

  private void recordUpsert(
      String alias, String actorSubject, String actorRole, String reason, String action) {
    long version = versions.bump();
    recorder.record(
        AuditActor.user(actorSubject, actorRole),
        action,
        TARGET,
        alias,
        null,
        reason,
        Map.of("alias", alias, "version", version),
        AuditResults.SUCCESS);
  }

  @Transactional(rollbackFor = Exception.class)
  public void delete(String alias, DeleteCommand cmd) {
    String checkedReason = ChangeReason.require(cmd.reason());
    if (!entries.existsById(alias)) {
      throw new NotFoundException("价目不存在: " + alias);
    }
    entries.deleteById(alias);
    long version = versions.bump();
    recorder.record(
        AuditActor.user(cmd.actorSubject(), cmd.actorRole()),
        AuditActions.PRICING_DELETE,
        TARGET,
        alias,
        null,
        checkedReason,
        Map.of("alias", alias, "version", version),
        AuditResults.SUCCESS);
  }

  @Transactional(readOnly = true, rollbackFor = Exception.class)
  public List<PricingView> list() {
    return entries.findAll().stream()
        .sorted(java.util.Comparator.comparing(PricingEntryEntity::getAlias))
        .map(this::toView)
        .toList();
  }

  private PricingView toView(PricingEntryEntity e) {
    return new PricingView(
        e.getAlias(),
        "db",
        e.getCurrency(),
        creditsToDecimal(e.getInputCredits()),
        creditsToDecimal(e.getCachedInputCredits()),
        creditsToDecimal(e.getOutputCredits()),
        e.getTimezone(),
        parseWindows(e.getTimeWindowsJson()),
        e.getUpdatedAt());
  }

  private static void validateMultiplier(List<TimeWindow> windows) {
    for (TimeWindow w : windows == null ? List.<TimeWindow>of() : windows) {
      if (StringUtils.isBlank(w.window())
          || w.multiplier() == null
          || !MULTIPLIER.matcher(w.multiplier()).matches()) {
        throw new IllegalArgumentException("time_windows 非法: multiplier 须为 ≤4 位小数的正数字符串 — " + w);
      }
    }
  }

  private String serialize(List<TimeWindow> windows) {
    try {
      return mapper.writeValueAsString(windows == null ? List.of() : windows);
    } catch (JacksonException e) {
      throw new IllegalArgumentException("time_windows 序列化失败", e);
    }
  }

  private List<TimeWindow> parseWindows(String json) {
    if (StringUtils.isBlank(json)) {
      return List.of();
    }
    try {
      return List.of(mapper.readValue(json, TimeWindow[].class));
    } catch (JacksonException e) {
      throw new IllegalArgumentException("time_windows 数据损坏: " + json, e);
    }
  }

  /** 将 credit 转为最多 9 位小数的十进制字符串。 */
  static String creditsToDecimal(long credits) {
    if (credits == 0) {
      return "0";
    }
    return BigDecimal.valueOf(credits, 9).stripTrailingZeros().toPlainString();
  }
}
