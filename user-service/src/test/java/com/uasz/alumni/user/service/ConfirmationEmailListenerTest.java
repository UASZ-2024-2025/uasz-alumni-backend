package com.uasz.alumni.user.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ConfirmationEmailListenerTest {

    @Mock EmailService emailService;

    private final ConfirmationEmailRequested event =
            new ConfirmationEmailRequested("awa.diop@uasz.sn", "Awa", "jeton-en-clair");

    @Test
    void sendsTheConfirmationEmail() {
        new ConfirmationEmailListener(emailService).onConfirmationEmailRequested(event);

        verify(emailService).sendConfirmationEmail("awa.diop@uasz.sn", "Awa", "jeton-en-clair");
    }

    @Test
    void warnsTheHolderOfAnExistingAccount() {
        new ConfirmationEmailListener(emailService).onAccountExists(new AccountExistsEmailRequested("awa.diop@uasz.sn", "Awa"));

        verify(emailService).sendAccountAlreadyExistsEmail("awa.diop@uasz.sn", "Awa");
    }

    @Test
    void anSmtpFailureOnTheExistingAccountEmailNeverPropagates() {
        doThrow(new IllegalStateException("SMTP down")).when(emailService).sendAccountAlreadyExistsEmail("awa.diop@uasz.sn", "Awa");

        assertThatCode(() -> new ConfirmationEmailListener(emailService)
                .onAccountExists(new AccountExistsEmailRequested("awa.diop@uasz.sn", "Awa"))).doesNotThrowAnyException();
    }

    @Test
    void anSmtpFailureNeverPropagates() {
        doThrow(new IllegalStateException("SMTP down"))
                .when(emailService).sendConfirmationEmail("awa.diop@uasz.sn", "Awa", "jeton-en-clair");

        assertThatCode(() -> new ConfirmationEmailListener(emailService).onConfirmationEmailRequested(event))
                .doesNotThrowAnyException();
    }
}
