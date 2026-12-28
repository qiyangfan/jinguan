package com.longzhong.jinguan.common;

import jakarta.servlet.http.HttpServletRequest;
import org.apache.commons.lang3.StringUtils;

/** 限流场景的客户端来源解析:仅在配置可信代理时读取 X-Forwarded-For。 */
public final class ClientIps {

  private ClientIps() {}

  /** 解析客户端来源 IP;非可信代理一律取远端地址。 */
  public static String resolve(HttpServletRequest request, boolean trustedProxy) {
    if (trustedProxy) {
      String forwarded = request.getHeader("X-Forwarded-For");
      if (StringUtils.isNotBlank(forwarded)) {
        return forwarded.split(",")[0].trim();
      }
    }
    return request.getRemoteAddr();
  }
}
