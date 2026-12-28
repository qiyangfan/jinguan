package com.longzhong.jinguan.serviceidentity;

import java.util.List;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/** 启用服务身份配置并在启动时做 fail-closed 校验。 */
@Configuration
@EnableConfigurationProperties(ServiceAuthProperties.class)
public class ServiceAuthConfig {

  public static final String MANAGED_MODE = "managed";
  public static final String LOCAL_MODE = "local";

  public ServiceAuthConfig(ServiceAuthProperties properties) {
    if (!MANAGED_MODE.equals(properties.mode()) && !LOCAL_MODE.equals(properties.mode())) {
      throw new IllegalStateException(
          "jinguan.service-auth.mode 只能是 local 或 managed: " + properties.mode());
    }
  }

  /** 目录中某服务可用的 scope 并集;未知或全部吊销的服务返回空。 */
  public static List<String> scopesForService(ServiceAuthProperties properties, String serviceId) {
    return properties.clients().values().stream()
        .filter(client -> !client.disabled())
        .filter(client -> serviceId != null && serviceId.equals(client.serviceId()))
        .flatMap(client -> client.scopeList().stream())
        .distinct()
        .toList();
  }

  /** 某服务的全部目录项均被吊销时视为服务身份已吊销;未知服务不算吊销。 */
  public static boolean isServiceDisabled(ServiceAuthProperties properties, String serviceId) {
    List<ServiceAuthProperties.Client> matching =
        properties.clients().values().stream()
            .filter(client -> serviceId != null && serviceId.equals(client.serviceId()))
            .toList();
    return !matching.isEmpty()
        && matching.stream().allMatch(ServiceAuthProperties.Client::disabled);
  }
}
