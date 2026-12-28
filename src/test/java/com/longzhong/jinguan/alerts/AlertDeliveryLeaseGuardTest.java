package com.longzhong.jinguan.alerts;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.longzhong.jinguan.lease.LeaseService;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;

/** 告警投递在失去租约后不得继续写回状态。 */
@SuppressWarnings("PMD.TooManyStaticImports")
class AlertDeliveryLeaseGuardTest {

  @Test
  void lostLeaseAfterSuccessfulChannelDoesNotMarkDelivered() throws Exception {
    LeaseService leases = mock(LeaseService.class);
    AtomicBoolean lost = new AtomicBoolean();
    when(leases.currentRunLost()).thenAnswer(invocation -> lost.get());
    AlertEventRepository repository = mock(AlertEventRepository.class);
    AlertEventEntity event = mock(AlertEventEntity.class);
    when(event.getStatus()).thenReturn(AlertStatus.PENDING);
    when(repository.findById("alert-1")).thenReturn(Optional.of(event));
    AlertDeliveryScheduler.AlertChannel channel = mock(AlertDeliveryScheduler.AlertChannel.class);
    when(channel.enabled()).thenReturn(true);
    doAnswer(
            invocation -> {
              lost.set(true);
              return null;
            })
        .when(channel)
        .deliver(event);
    PlatformTransactionManager transactionManager = mock(PlatformTransactionManager.class);
    AlertDeliveryScheduler scheduler =
        new AlertDeliveryScheduler(
            repository,
            List.of(channel),
            new AlertProperties(null, null, List.of(), false, List.of(), 900, 5, 30, null),
            leases,
            transactionManager);

    scheduler.deliverOne("alert-1");

    assertTrue(lost.get(), "通道返回前租约应已丢失");
    verify(channel).deliver(event);
    verify(repository, never()).save(any());
    verifyNoInteractions(transactionManager);
  }
}
