package com.longzhong.jinguan.security;

import java.time.Instant;

/** break-glass 签发事件:签发事务提交后由 audit 模块镜像到 control_audit(security 不反向依赖 audit)。 */
public record BreakGlassIssuedEvent(
    String subject, String sourceIp, Instant issuedAt, Instant expiresAt) {}
