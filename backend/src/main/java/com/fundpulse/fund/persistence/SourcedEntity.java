package com.fundpulse.fund.persistence;

import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import java.time.LocalDate;

/** A row with its source. Fund data is only read here, so entities have no setters. */
@MappedSuperclass
public abstract class SourcedEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String providerCode;
    private LocalDate sourceAsOf;

    public Long getId() {
        return id;
    }

    public String getProviderCode() {
        return providerCode;
    }

    /** Date of the edition of the source that the row was read from. */
    public LocalDate getSourceAsOf() {
        return sourceAsOf;
    }
}
