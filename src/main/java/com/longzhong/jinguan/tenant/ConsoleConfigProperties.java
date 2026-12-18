package com.longzhong.jinguan.tenant;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** 租户控制台跳转配置;服务管理台地址由部署注入,未配置即不渲染入口。 */
@ConfigurationProperties(prefix = "jinguan.console")
public record ConsoleConfigProperties(String serviceConsoleUrl) {

  public ConsoleConfigProperties {
    serviceConsoleUrl = serviceConsoleUrl == null ? "" : serviceConsoleUrl.trim();
  }

  public boolean serviceConsoleConfigured() {
    return !serviceConsoleUrl.isEmpty();
  }
}
