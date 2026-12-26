package com.fundpulse.admin.domain;

/**
 * Who sends a request or runs a command.
 *
 * @param name   a username, or one of the fixed names below
 * @param person false for the shared token and the account command, which cannot say who is behind them
 */
public record Actor(String name, Role role, boolean person) {

    /** No account may have the name of this one or the next. */
    public static final Actor TOKEN = new Actor("token", Role.OPERATOR, false);
    public static final Actor COMMAND = new Actor("command", Role.OPERATOR, false);
}
