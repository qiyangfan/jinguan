package com.longzhong.jinguan.oidc;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.CollectionUtils;

/** Keycloak OIDC RP 配置；client secret 只从环境变量注入。 */
@ConfigurationProperties(prefix = "jinguan.oidc")
public record OidcProperties(
    boolean enabled,
    String issuer,
    String clientId,
    String clientSecret,
    String redirectUri,
    String postLogoutRedirectUri,
    String frontendSuccessUrl,
    List<String> scopes,
    Duration connectTimeoutMs,
    Duration readTimeoutMs) {

  public OidcProperties {
    scopes =
        List.copyOf(
            CollectionUtils.isEmpty(scopes) ? List.of("openid", "profile", "email") : scopes);
    frontendSuccessUrl = frontendSuccessUrl == null ? "/" : frontendSuccessUrl;
    connectTimeoutMs = connectTimeoutMs == null ? Duration.ofMillis(3000) : connectTimeoutMs;
    readTimeoutMs = readTimeoutMs == null ? Duration.ofMillis(5000) : readTimeoutMs;
  }
}
