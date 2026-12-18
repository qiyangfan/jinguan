package com.longzhong.jinguan.tenant;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** 控制台跳转配置只读视图;服务管理台地址由部署注入,租户页按租户追加 tenant 参数跳转。 */
@RestController
@PreAuthorize("hasRole('ADMIN')")
public class ConsoleConfigController {

  private final ConsoleConfigProperties properties;

  public ConsoleConfigController(ConsoleConfigProperties properties) {
    this.properties = properties;
  }

  @GetMapping("/admin/console-config")
  public ConsoleConfigView config() {
    return new ConsoleConfigView(properties.serviceConsoleUrl());
  }

  /** 跳转配置视图;未配置时为空串,前端按空值隐藏入口。 */
  public record ConsoleConfigView(String serviceConsoleUrl) {}
}
