package com.fundpulse.shared.api;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Names the job that a scheduled method runs, so that operators can see when it runs next. */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface ScheduledJob {

    /** The code of the job, as in {@link JobHistory}. */
    String value();
}
