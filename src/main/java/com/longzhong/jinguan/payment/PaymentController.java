package com.longzhong.jinguan.payment;

import com.longzhong.jinguan.security.LoginUser;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 支付下单、回调与订单查询接口。 */
@RestController
@RequestMapping("/payments")
@Validated
public class PaymentController {

  private final PaymentService payments;

  public PaymentController(PaymentService payments) {
    this.payments = payments;
  }

  /** 下单请求体；金额以 credit 整数表示。 */
  public record CreateRequest(
      @NotBlank String provider, @Positive long amountCredits, @NotBlank String currency) {}

  /** 当前用户创建支付单。 */
  @PostMapping("/orders")
  public CreatedOrderView create(
      @AuthenticationPrincipal LoginUser user, @RequestBody @Validated CreateRequest req) {
    return payments.createOrder(
        req.provider(), user.subject(), req.amountCredits(), req.currency());
  }

  /** 模拟收银台确认支付。 */
  @PostMapping("/mock/{orderId}/pay")
  public CallbackResultView mockPay(@PathVariable String orderId) {
    return payments.handleCallback(
        MockPaymentProvider.PROVIDER_NAME,
        orderId,
        new PaymentProvider.CallbackPayload(orderId, "mock-" + orderId, "PAID", "mock-signature"));
  }

  /** 分页查询当前用户的订单。 */
  @GetMapping("/orders")
  public List<MockOrderView> orders(
      @AuthenticationPrincipal LoginUser user,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return payments.list(user.subject(), page, size).stream().map(MockOrderView::of).toList();
  }

  /** 查询本人订单；非本人订单返回 404。 */
  @GetMapping("/orders/{orderId}")
  public OrderQueryView query(
      @AuthenticationPrincipal LoginUser user, @PathVariable String orderId) {
    return payments.query(MockPaymentProvider.PROVIDER_NAME, orderId, user.subject());
  }
}
