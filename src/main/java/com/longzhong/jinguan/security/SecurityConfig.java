package com.longzhong.jinguan.security;

import jakarta.servlet.DispatcherType;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;

/** Web 安全配置：无状态双 token 认证、匿名端点白名单与管理员角色。 */
@Configuration
@EnableMethodSecurity
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class SecurityConfig {

  @Bean
  public SecurityFilterChain filterChain(
      HttpSecurity http,
      JwtAuthFilter jwtAuthFilter,
      List<SecurityFilterChainCustomizer> customizers)
      throws Exception {
    // codeql[java/spring-disabled-csrf-protection] 无状态 Bearer 认证:JwtAuthFilter 只读
    // Authorization 头,无 cookie 凭据参与写请求,跨站请求无法携带身份,CSRF 不适用。
    http.csrf(AbstractHttpConfigurer::disable) // API 使用无状态 token 认证。
        .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .authorizeHttpRequests(
            auth ->
                // 放行错误与转发分发，保留原始错误响应。
                auth.dispatcherTypeMatchers(DispatcherType.ERROR, DispatcherType.FORWARD)
                    .permitAll()
                    .requestMatchers("/auth/**", "/actuator/health")
                    .permitAll()
                    // 指标端点匿名可读，依赖部署网络隔离。
                    .requestMatchers("/actuator/prometheus")
                    .permitAll()
                    // OpenAPI 文档供契约检查和前端类型生成使用。
                    .requestMatchers("/v3/api-docs/**")
                    .permitAll()
                    // JWKS 公钥集匿名可读,供 RP 验签。
                    .requestMatchers(HttpMethod.GET, "/.well-known/jwks.json")
                    .permitAll()
                    // 页面骨架可匿名读取；受保护操作由 API 认证。
                    .requestMatchers(HttpMethod.GET, "/", "/index.html", "/assets/**")
                    .permitAll()
                    // 页面白名单与前端路由保持一致。
                    .requestMatchers(
                        HttpMethod.GET,
                        "/wallet",
                        "/payments",
                        "/pricing",
                        "/topology",
                        "/keys",
                        "/control",
                        "/tenants",
                        "/plans",
                        "/policies",
                        "/catalog",
                        "/services",
                        "/commands",
                        "/sagas",
                        "/audit",
                        "/usage",
                        "/login")
                    .permitAll()
                    // 历史数据面拉取端点仍按已登记契约匿名+网络隔离;新增控制端点一律服务身份认证。
                    .requestMatchers(
                        HttpMethod.GET, "/control/v1/pricing", "/control/v1/key-revocations")
                    .permitAll()
                    // 新控制面服务入口:控制器内做服务身份(scope)认证。
                    .requestMatchers(
                        "/control/v1/snapshot",
                        "/control/v1/commands/**",
                        "/control/v1/registry/**",
                        "/control/v1/alerts/operational")
                    .permitAll()
                    // ingest 使用独立静态 token/服务身份,由控制器校验。
                    .requestMatchers("/ingest/**")
                    .permitAll()
                    // 渠道回调的签名由对应适配器校验。
                    .requestMatchers(HttpMethod.POST, "/payments/mock/*/pay")
                    .permitAll()
                    .requestMatchers("/admin/**")
                    .hasRole("ADMIN")
                    .anyRequest()
                    .authenticated())
        .addFilterBefore(jwtAuthFilter, BasicAuthenticationFilter.class);
    customizers.forEach(customizer -> customizer.customize(http));
    return http.build();
  }
}
