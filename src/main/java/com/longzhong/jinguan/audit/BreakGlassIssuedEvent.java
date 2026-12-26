package com.longzhong.jinguan.audit;

import java.time.Instant;

/** break-glass 签发事件:security 发布、audit 镜像落审计;事件类型归 audit 所有,保持 security→audit 单向依赖。 */
public record BreakGlassIssuedEvent(
    String subject, String sourceIp, Instant issuedAt, Instant expiresAt) {}
