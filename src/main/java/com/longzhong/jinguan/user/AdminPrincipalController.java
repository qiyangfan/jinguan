package com.longzhong.jinguan.user;

import com.longzhong.jinguan.audit.AuditActions;
import com.longzhong.jinguan.audit.AuditActor;
import com.longzhong.jinguan.audit.AuditRecorder;
import com.longzhong.jinguan.audit.AuditResults;
import com.longzhong.jinguan.security.LoginUser;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 管理员维护本地禁用状态;角色由 Keycloak client roles 管理。 */
@RestController
@RequestMapping("/admin/users")
@Validated
@PreAuthorize("hasRole('ADMIN')")
public class AdminPrincipalController {

  private static final Logger LOG = LoggerFactory.getLogger(AdminPrincipalController.class);
  private static final String PRINCIPAL_TARGET = "principal";

  private final PrincipalService principals;
  private final RefreshTokenService refreshTokens;
  private final AuditRecorder recorder;

  public AdminPrincipalController(
      PrincipalService principals, RefreshTokenService refreshTokens, AuditRecorder recorder) {
    this.principals = principals;
    this.refreshTokens = refreshTokens;
    this.recorder = recorder;
  }

  /** 禁用请求体:变更原因必填,写入审计。 */
  public record PrincipalReasonRequest(@jakarta.validation.constraints.NotBlank String reason) {}

  @PostMapping("/{subject}/disable")
  public ResponseEntity<Void> disable(
      @PathVariable String subject,
      @jakarta.validation.Valid @RequestBody PrincipalReasonRequest request,
      @AuthenticationPrincipal LoginUser actor) {
    principals.updateDisabled(subject, true);
    refreshTokens.revokeAll(subject);
    recorder.record(
        AuditActor.user(actor.subject(), actor.role()),
        AuditActions.PRINCIPAL_DISABLE,
        PRINCIPAL_TARGET,
        subject,
        null,
        request.reason(),
        Map.of("subject", subject, "disabled", true, "tokensRevoked", true),
        AuditResults.SUCCESS);
    LOG.info("principal disabled actor={} subject={}", actor.subject(), subject);
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/{subject}/enable")
  public ResponseEntity<Void> enable(
      @PathVariable String subject,
      @jakarta.validation.Valid @RequestBody PrincipalReasonRequest request,
      @AuthenticationPrincipal LoginUser actor) {
    principals.updateDisabled(subject, false);
    recorder.record(
        AuditActor.user(actor.subject(), actor.role()),
        AuditActions.PRINCIPAL_ENABLE,
        PRINCIPAL_TARGET,
        subject,
        null,
        request.reason(),
        Map.of("subject", subject, "disabled", false),
        AuditResults.SUCCESS);
    LOG.info("principal enabled actor={} subject={}", actor.subject(), subject);
    return ResponseEntity.noContent().build();
  }
}
