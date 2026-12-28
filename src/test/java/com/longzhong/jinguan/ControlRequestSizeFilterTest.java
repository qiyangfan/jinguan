package com.longzhong.jinguan;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.longzhong.jinguan.ratelimit.ControlRequestSizeFilter;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

class ControlRequestSizeFilterTest {

  private static final ObjectMapper MAPPER = JsonMapper.builder().build();

  @Test
  void rejectsOversizedRequestWithUnknownLength() throws Exception {
    ControlRequestSizeFilter filter = new ControlRequestSizeFilter(MAPPER, 1024);
    MockHttpServletResponse response = new MockHttpServletResponse();
    AtomicBoolean reachedChain = new AtomicBoolean();

    filter.doFilter(
        unknownLengthRequest(new byte[1025]),
        response,
        (request, servletResponse) -> reachedChain.set(true));

    assertEquals(413, response.getStatus(), "未知长度的超限请求仍须返回 413");
    assertFalse(reachedChain.get(), "超限请求不得进入后续处理");
  }

  @Test
  void preservesAcceptedRequestBodyWithUnknownLength() throws Exception {
    ControlRequestSizeFilter filter = new ControlRequestSizeFilter(MAPPER, 1024);
    byte[] expected = "{\"name\":\"small\"}".getBytes(StandardCharsets.UTF_8);
    AtomicReference<byte[]> forwardedBody = new AtomicReference<>();

    filter.doFilter(
        unknownLengthRequest(expected),
        new MockHttpServletResponse(),
        (request, response) -> forwardedBody.set(request.getInputStream().readAllBytes()));

    assertArrayEquals(expected, forwardedBody.get(), "允许的未知长度请求必须把原请求体交给后续处理");
  }

  private static MockHttpServletRequest unknownLengthRequest(byte[] content) {
    MockHttpServletRequest request =
        new MockHttpServletRequest("POST", "/admin/tenants") {
          @Override
          public long getContentLengthLong() {
            return -1;
          }
        };
    request.setContent(content);
    return request;
  }
}
