package com.longzhong.jinguan.projection;

import com.longzhong.jinguan.common.NotFoundException;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** 服务只读投影:经服务只读 API 拉取并缓存 last-known;服务不可用返回 STALE/UNKNOWN, 敏感键在缓存前脱敏;不直连服务库。 */
@Service
public class ProjectionService {

  private static final Logger log = LoggerFactory.getLogger(ProjectionService.class);
  private static final Pattern SENSITIVE_KEY =
      Pattern.compile(
          ".*(password|passwd|token|secret|credential|api[_-]?key|authorization|connection|dsn).*",
          Pattern.CASE_INSENSITIVE);
  private static final String MASK = "***";

  private final ServiceProjectionRepository projections;
  private final ServiceReadClient readClient;
  private final ServiceReadProperties properties;
  private final ObjectMapper mapper;
  private final org.springframework.transaction.support.TransactionTemplate tx;

  public ProjectionService(
      ServiceProjectionRepository projections,
      ServiceReadClient readClient,
      ServiceReadProperties properties,
      ObjectMapper mapper,
      org.springframework.transaction.PlatformTransactionManager transactionManager) {
    this.projections = projections;
    this.readClient = readClient;
    this.properties = properties;
    this.mapper = mapper;
    this.tx = new org.springframework.transaction.support.TransactionTemplate(transactionManager);
  }

  /** 投影视图:state ∈ FRESH/STALE/UNKNOWN;UNKNOWN 不携带数据。 */
  public record ProjectionView(
      String serviceId,
      String state,
      boolean mappingConfigured,
      String version,
      String etag,
      Instant observedAt,
      Instant fetchedAt,
      JsonNode sections) {}

  @SuppressWarnings("PMD.DoNotUseThreads") // 线程中断标志必须恢复,否则吞掉取消语义
  public ProjectionView get(String serviceId) {
    String baseUrl = properties.baseUrlOf(serviceId);
    if (baseUrl == null) {
      return unknown(serviceId, false);
    }
    // 缓存读用小事务,尽快归还连接;拉取(HTTP)严格在事务外,避免网络等待占住连接池。
    var cached = tx.execute(s -> projections.findById(serviceId));
    if (cached.isPresent()
        && cached
            .get()
            .getFetchedAt()
            .plusSeconds(properties.ttlSeconds())
            .isAfter(Instant.now())) {
      return viewOf(cached.get(), true);
    }
    try {
      Instant attemptStartedAt = Instant.now();
      ServiceReadClient.RawProjection raw = readClient.fetch(serviceId, baseUrl);
      String sanitized = sanitize(raw.sectionsJson()).toString();
      ServiceProjectionEntity saved = saveIfFresh(serviceId, raw, sanitized, attemptStartedAt);
      return viewOf(saved, true);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return staleOrUnknown(serviceId, cached);
    } catch (IOException | RuntimeException e) {
      log.warn("服务只读投影拉取失败 service={}: {}", serviceId, e.getMessage());
      return staleOrUnknown(serviceId, cached);
    }
  }

  private ProjectionView staleOrUnknown(
      String serviceId, java.util.Optional<ServiceProjectionEntity> cached) {
    return cached.map(entity -> viewOf(entity, true)).orElseGet(() -> unknown(serviceId, true));
  }

  private ServiceProjectionEntity saveIfFresh(
      String serviceId,
      ServiceReadClient.RawProjection raw,
      String sanitized,
      Instant attemptStartedAt) {
    try {
      return tx.execute(s -> {
        int updated =
            projections.updateIfNotNewer(
                serviceId,
                raw.etag(),
                raw.version(),
                raw.observedAt(),
                Instant.now(),
                sanitized,
                attemptStartedAt);
        if (updated > 0) {
          return projections.findById(serviceId).orElseThrow();
        }
        var existing = projections.findById(serviceId);
        if (existing.isPresent()) {
          return existing.get();
        }
        return projections.saveAndFlush(
            ServiceProjectionEntity.of(
                serviceId, raw.etag(), raw.version(), raw.observedAt(), sanitized));
      });
    } catch (org.springframework.dao.DataIntegrityViolationException race) {
      log.info("投影并发写入竞争 service={},保留已落库版本", serviceId);
      ServiceProjectionEntity winner =
          tx.execute(s -> projections.findById(serviceId).orElse(null));
      if (winner != null) {
        return winner;
      }
      throw race;
    }
  }

  @Transactional(rollbackFor = Exception.class)
  public int purgeExpired(Instant cutoff) {
    List<ServiceProjectionEntity> expired = projections.findByFetchedAtBefore(cutoff);
    projections.deleteAll(expired);
    return expired.size();
  }

  /** 导出脱敏后的 sections JSON。 */
  public String exportJson(String serviceId) {
    ProjectionView view = get(serviceId);
    if (ProjectionState.UNKNOWN.equals(view.state())) {
      throw new NotFoundException("服务无可用投影: " + serviceId);
    }
    return view.sections() == null ? "{}" : view.sections().toString();
  }

  private ProjectionView unknown(String serviceId, boolean mappingConfigured) {
    return new ProjectionView(
        serviceId, ProjectionState.UNKNOWN, mappingConfigured, null, null, null, null, null);
  }

  private ProjectionView viewOf(ServiceProjectionEntity entity, boolean mappingConfigured) {
    Instant observed = entity.getObservedAt();
    boolean fresh =
        observed != null
            && observed.plusSeconds(properties.staleAfterSeconds()).isAfter(Instant.now());
    JsonNode sections;
    try {
      sections = mapper.readTree(entity.getPayloadJson());
    } catch (RuntimeException e) {
      // 缓存载荷损坏按空 sections 展示而非 500;留痕以便定位是哪个服务的缓存坏了。
      log.warn("投影缓存载荷解析失败 service={}: {}", entity.getServiceId(), e.getMessage());
      sections = mapper.createObjectNode();
    }
    return new ProjectionView(
        entity.getServiceId(),
        fresh ? ProjectionState.FRESH : ProjectionState.STALE,
        mappingConfigured,
        entity.getVersion(),
        entity.getEtag(),
        observed,
        entity.getFetchedAt(),
        sections);
  }

  /** 递归替换敏感键值后再入缓存;不保留凭据/token/连接串原值。 */
  JsonNode sanitize(String sectionsJson) {
    JsonNode node;
    try {
      node = mapper.readTree(sectionsJson);
    } catch (RuntimeException e) {
      log.warn("上游投影载荷解析失败,按空 sections 入缓存: {}", e.getMessage());
      return mapper.createObjectNode();
    }
    Object converted = mapper.convertValue(node, Object.class);
    Object redacted = redactValue(converted);
    return mapper.valueToTree(redacted);
  }

  private Object redactValue(Object value) {
    if (value instanceof Map<?, ?> map) {
      Map<String, Object> result = new LinkedHashMap<>();
      map.forEach((key, nested) -> {
        String name = String.valueOf(key);
        result.put(name, SENSITIVE_KEY.matcher(name).matches() ? MASK : redactValue(nested));
      });
      return result;
    }
    if (value instanceof List<?> list) {
      return list.stream().map(this::redactValue).toList();
    }
    return value;
  }

  /** 清理任务以长租约运行。 */
  static Duration cleanupLease() {
    return Duration.ofMinutes(30);
  }
}
