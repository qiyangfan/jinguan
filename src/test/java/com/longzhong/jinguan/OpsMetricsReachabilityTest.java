package com.longzhong.jinguan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.micrometer.metrics.test.autoconfigure.AutoConfigureMetrics;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.client.RestTestClient;

/**
 * 用随机端口验证 Prometheus 端点的真实响应。
 *
 * <p>MockMvc 下未映射路径可能回落到 SPA，因此端点可达性需在 Servlet 容器中检查。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMetrics // 测试上下文需显式启用指标导出。
@AutoConfigureRestTestClient
@TestPropertySource(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:jinguan-metrics-port;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "spring.jpa.hibernate.ddl-auto=validate",
      "jinguan.security.jwt-secret=test-secret-0123456789abcdef-0123456789abcdef",
    })
class OpsMetricsReachabilityTest {

  @Autowired RestTestClient rest;

  @Test
  @DisplayName("prometheus端点经真容器可达且为004文本")
  void prometheusReachableInRealContainerAs004Text() {
    var result =
        rest.get()
            .uri("/actuator/prometheus")
            .exchange()
            .expectStatus()
            .is2xxSuccessful()
            .expectBody(String.class)
            .returnResult();

    String contentType = String.valueOf(result.getResponseHeaders().getContentType());
    assertTrue(
        contentType.startsWith("text/plain"),
        "必须是 Prometheus 文本格式而非 SPA 回退,实际 Content-Type:" + contentType);
    assertTrue(contentType.contains("version=0.0.4"), "文本协议版本必须为 0.0.4,实际:" + contentType);

    String body = result.getResponseBody();
    assertNotNull(body, "响应体不得为空");
    assertTrue(
        body.contains("jinguan_control_pull_total"),
        "业务序列必须在场(埋点写入而导出蒸发即此断言变红),实际前 200 字:" + body.substring(0, 200));
    assertTrue(body.contains("application=\"jinguan\""), "每条序列必须带 application 标签(多实例聚合的区分维度)");
  }

  @Test
  @DisplayName("健康检查与指标同端口可达")
  void healthAndMetricsReachableOnSamePort() {
    var result = rest.get().uri("/actuator/health").exchange().returnResult(String.class);
    assertEquals(200, result.getStatus().value(), "health 路径与承载语义不得改变(镜像 HEALTHCHECK 依赖)");
  }

  @Test
  @DisplayName("封闭词表序列在零值时即存在")
  void closedVocabularySeriesExistAtZero() {
    String body =
        rest.get()
            .uri("/actuator/prometheus")
            .exchange()
            .expectStatus()
            .is2xxSuccessful()
            .expectBody(String.class)
            .returnResult()
            .getResponseBody();
    assertNotNull(body, "响应体不得为空");
    // 告警无法区分零值与缺失序列，因此必需序列需在启动时注册。
    List<String> required =
        List.of(
            "jinguan_ingest_rows_total{application=\"jinguan\",outcome=\"accepted\"}",
            "jinguan_wallet_operations_total{application=\"jinguan\",kind=\"debit\","
                + "outcome=\"rejected_conflict\"}",
            "jinguan_payment_orders_total{application=\"jinguan\",event=\"created\"}",
            "jinguan_control_pull_total{application=\"jinguan\",outcome=\"full\","
                + "pipe=\"pricing\"}",
            "jinguan_control_pull_total{application=\"jinguan\",outcome=\"full\","
                + "pipe=\"key_revocations\"}");
    for (String series : required) {
      assertTrue(body.contains(series), "启动期应预建零值序列,缺失:" + series);
    }
  }
}
