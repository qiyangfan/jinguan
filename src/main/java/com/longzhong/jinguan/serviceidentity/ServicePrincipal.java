package com.longzhong.jinguan.serviceidentity;

import com.longzhong.jinguan.common.ForbiddenException;
import java.util.List;

/** 通过校验的服务调用方身份;能力边界由目录 scope 决定。 */
public record ServicePrincipal(String serviceId, String clientId, List<String> scopes) {

  public ServicePrincipal {
    scopes = List.copyOf(scopes);
  }

  /** 确认请求声明的服务与已认证身份一致。 */
  public void requireOwnService(String claimedServiceId) {
    if (claimedServiceId == null || !claimedServiceId.equals(serviceId)) {
      throw new ForbiddenException("服务身份与目标服务不一致");
    }
  }
}
