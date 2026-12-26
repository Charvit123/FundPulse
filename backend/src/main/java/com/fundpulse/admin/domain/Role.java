package com.fundpulse.admin.domain;

public enum Role {
    /** Sees everything here and changes nothing. */
    VIEWER,
    /** Also starts jobs, pauses schedules and records rights. */
    OPERATOR
}
