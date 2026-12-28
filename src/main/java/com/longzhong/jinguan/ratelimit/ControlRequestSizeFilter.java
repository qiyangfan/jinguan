package com.longzhong.jinguan.ratelimit;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

/** 控制面请求体大小上限:超限直接 413,避免大载荷占用资源。 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public final class ControlRequestSizeFilter extends OncePerRequestFilter {

  private final ObjectMapper mapper;
  private final long maxBytes;

  public ControlRequestSizeFilter(
      ObjectMapper mapper, @Value("${jinguan.control.max-request-bytes:1048576}") long maxBytes) {
    super();
    if (maxBytes < 0 || maxBytes >= Integer.MAX_VALUE) {
      throw new IllegalArgumentException("jinguan.control.max-request-bytes 必须在 0 到 2147483646 之间");
    }
    this.mapper = mapper;
    this.maxBytes = maxBytes;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    if (!ControlPaths.applies(request)) {
      chain.doFilter(request, response);
      return;
    }

    long contentLength = request.getContentLengthLong();
    if (contentLength > maxBytes) {
      reject(response);
      return;
    }
    if (contentLength >= 0) {
      chain.doFilter(request, response);
      return;
    }

    byte[] body = request.getInputStream().readNBytes((int) maxBytes + 1);
    if (body.length > maxBytes) {
      reject(response);
      return;
    }
    chain.doFilter(new CachedBodyRequest(request, body), response);
  }

  private void reject(HttpServletResponse response) throws IOException {
    response.setStatus(HttpStatus.PAYLOAD_TOO_LARGE.value());
    response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    mapper.writeValue(
        response.getOutputStream(),
        ProblemDetail.forStatusAndDetail(HttpStatus.PAYLOAD_TOO_LARGE, "控制面请求体超过上限"));
  }

  private static final class CachedBodyRequest extends HttpServletRequestWrapper {

    private final byte[] body;
    private ServletInputStream inputStream;
    private BufferedReader reader;

    private CachedBodyRequest(HttpServletRequest request, byte[] body) {
      super(request);
      this.body = body;
    }

    @Override
    public ServletInputStream getInputStream() {
      if (inputStream == null) {
        ByteArrayInputStream stream = new ByteArrayInputStream(body);
        inputStream =
            new ServletInputStream() {
              @Override
              public int read() {
                return stream.read();
              }

              @Override
              public boolean isFinished() {
                return stream.available() == 0;
              }

              @Override
              public boolean isReady() {
                return true;
              }

              @Override
              public void setReadListener(ReadListener listener) {
                if (listener == null) {
                  throw new IllegalArgumentException("ReadListener 不能为空");
                }
                try {
                  if (!isFinished()) {
                    listener.onDataAvailable();
                  }
                  if (isFinished()) {
                    listener.onAllDataRead();
                  }
                } catch (IOException e) {
                  listener.onError(e);
                }
              }
            };
      }
      return inputStream;
    }

    @Override
    public BufferedReader getReader() throws IOException {
      if (reader == null) {
        String encoding = getCharacterEncoding();
        Charset charset =
            encoding == null ? StandardCharsets.ISO_8859_1 : Charset.forName(encoding);
        reader = new BufferedReader(new InputStreamReader(getInputStream(), charset));
      }
      return reader;
    }
  }
}
