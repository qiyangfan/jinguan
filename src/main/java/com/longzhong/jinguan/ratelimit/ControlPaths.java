package com.longzhong.jinguan.ratelimit;

import jakarta.servlet.http.HttpServletRequest;

/** 控制面路径前缀的唯一出处:限流与请求体大小过滤共用,防止两处漂移。 */
public final class ControlPaths {

  private ControlPaths() {}

  /** 是否命中控制面路径(/control/ /ingest/ /admin/)。 */
  public static boolean applies(HttpServletRequest request) {
    String path = request.getRequestURI();
    return path.startsWith("/control/")
        || path.startsWith("/ingest/")
        || path.startsWith("/admin/");
  }
}
