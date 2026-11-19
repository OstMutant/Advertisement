package org.ost.platform.user.model;

import lombok.NonNull;

import java.util.Locale;

/** An email address in the one form the system stores and compares it in: trimmed and lower-cased, so one address is one account whatever its letter case. */
public record EmailAddress(@NonNull String value) {

    public EmailAddress {
        value = value.trim().toLowerCase(Locale.ROOT);
    }
}
