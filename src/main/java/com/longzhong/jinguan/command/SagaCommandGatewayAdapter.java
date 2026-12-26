package com.longzhong.jinguan.command;

import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/** 命令域对外端口的服务端实现:委托内部 Service,视图逐字段转成端口契约 record。 */
@Component
public class SagaCommandGatewayAdapter implements SagaCommandGateway {

  private final CommandService commands;
  private final CommandQueryService commandQueries;

  public SagaCommandGatewayAdapter(CommandService commands, CommandQueryService commandQueries) {
    this.commands = commands;
    this.commandQueries = commandQueries;
  }

  @Override
  @SuppressWarnings("PMD.UseObjectForClearerAPI") // 与端口签名一致,理由见 SagaCommandGateway#submit
  public SubmitResult submit(
      String serviceId,
      String action,
      int actionSchemaVersion,
      JsonNode params,
      String reason,
      String actor,
      String idempotencyKey) {
    CommandService.SubmitResult submit =
        commands.submit(
            serviceId, action, actionSchemaVersion, params, reason, actor, idempotencyKey);
    return new SubmitResult(toView(submit.command()), submit.replayed());
  }

  @Override
  public CommandView get(String id) {
    return toView(commandQueries.get(id));
  }

  private static CommandView toView(CommandService.CommandView view) {
    return new CommandView(
        view.id(),
        view.serviceId(),
        view.action(),
        view.actionSchemaVersion(),
        view.params(),
        view.reason(),
        view.actor(),
        view.status(),
        view.attempts(),
        view.maxAttempts(),
        view.claimedBy(),
        view.result(),
        view.error(),
        view.createdAt(),
        view.updatedAt(),
        view.finishedAt());
  }
}
