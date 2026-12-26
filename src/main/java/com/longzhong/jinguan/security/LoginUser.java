package com.longzhong.jinguan.security;

import java.security.Principal;
import java.time.Instant;

/** JWT 认证主体:横切词汇,任何业务模块都以它接收当前管理员/用户身份 (原先嵌在 JwtService 内,导致依赖 security 的模块连带指向 JWT 实现)。 */
public record LoginUser(String subject, String username, String role, String jti, Instant expiresAt)
    implements Principal {

  @Override
  public String getName() {
    return username;
  }

  public String authority() {
    return "ROLE_" + role;
  }
}
