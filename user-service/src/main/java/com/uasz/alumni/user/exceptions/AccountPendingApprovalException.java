package com.uasz.alumni.user.exceptions;

import org.springframework.http.HttpStatus;

/** 403 : adresse confirmée, mais le compte attend la validation d'un administrateur (enseignant, ALUM-271). */
public class AccountPendingApprovalException extends ApiException {
    public AccountPendingApprovalException() {
        super(HttpStatus.FORBIDDEN, "ACCOUNT_PENDING_APPROVAL",
                "Votre adresse est confirmée. Votre compte doit encore être validé par un administrateur.");
    }
}
