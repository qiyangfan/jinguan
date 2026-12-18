package com.longzhong.jinguan.security;

import org.springframework.security.config.annotation.web.builders.HttpSecurity;

/** 允许其他模块向安全过滤器链添加模块自有的过滤器。 */
@FunctionalInterface
public interface SecurityFilterChainCustomizer {

  /** 将模块过滤器配置到安全过滤器链。 */
  void customize(HttpSecurity http);
}
