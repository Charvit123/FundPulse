package com.fundpulse.admin.domain;

import java.time.Instant;

/**
 * @param codeSecret  encrypted, or null when the account has no one-time codes
 * @param lockedUntil null unless there were too many wrong attempts
 * @param version     goes up with every change of the account
 */
public record Account(long id, String username, Role role, String passwordHash, String codeSecret,
        Instant lockedUntil, int version, boolean disabled) {

    /** Keeps the hash and the secret out of logs. */
    @Override
    public String toString() {
        return "Account[" + username + ", " + role + "]";
    }
}
