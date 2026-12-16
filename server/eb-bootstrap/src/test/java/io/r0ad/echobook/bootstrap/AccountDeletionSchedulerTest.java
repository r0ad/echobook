package io.r0ad.echobook.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import io.r0ad.echobook.application.auth.AccountDeletionService;
import org.junit.jupiter.api.Test;

class AccountDeletionSchedulerTest {

  @Test
  void runPurgesDueAccountsAndReturnsCount() {
    AccountDeletionService service = mock(AccountDeletionService.class);
    given(service.purgeDueAccounts()).willReturn(2);
    AccountDeletionScheduler scheduler = new AccountDeletionScheduler(service);

    assertThat(scheduler.run()).isEqualTo(2);

    verify(service).purgeDueAccounts();
  }
}
