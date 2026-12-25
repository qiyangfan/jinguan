package com.longzhong.jinguan.ratelimit;

import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 将控制面限流过滤器限定在 Spring Security 过滤器链内运行。 */
@Configuration(proxyBeanMethods = false)
class ControlRateLimitFilterConfiguration {

  /** 禁止限流过滤器在安全链外被 Servlet 容器重复注册。 */
  @Bean
  FilterRegistrationBean<ControlRateLimitFilter> controlRateLimitFilterRegistration(
      ControlRateLimitFilter filter) {
    FilterRegistrationBean<ControlRateLimitFilter> registration =
        new FilterRegistrationBean<>(filter);
    registration.setEnabled(false);
    return registration;
  }
}
