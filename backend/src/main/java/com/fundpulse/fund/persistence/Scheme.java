package com.fundpulse.fund.persistence;

import com.fundpulse.fund.domain.SchemeStatus;
import com.fundpulse.fund.domain.SchemeStructure;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ManyToOne;
import java.time.LocalDate;
import org.hibernate.annotations.Immutable;

/** One fund with one portfolio. Everything except the AMC and name can be null, when no source states it. */
@Entity
@Immutable
public class Scheme extends SourcedEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Amc amc;
    @ManyToOne(fetch = FetchType.LAZY)
    private FundCategory category;
    @ManyToOne(fetch = FetchType.LAZY)
    private Benchmark benchmark;
    private String name;
    @Enumerated(EnumType.STRING)
    private SchemeStructure structure;
    @Enumerated(EnumType.STRING)
    private SchemeStatus status;
    private LocalDate statusAsOf;
    @ManyToOne(fetch = FetchType.LAZY)
    private Scheme mergedIntoScheme;
    private LocalDate launchDate;

    protected Scheme() {
    }

    public Amc getAmc() {
        return amc;
    }

    public FundCategory getCategory() {
        return category;
    }

    public Benchmark getBenchmark() {
        return benchmark;
    }

    public String getName() {
        return name;
    }

    public SchemeStructure getStructure() {
        return structure;
    }

    public SchemeStatus getStatus() {
        return status;
    }

    public LocalDate getStatusAsOf() {
        return statusAsOf;
    }

    public Scheme getMergedIntoScheme() {
        return mergedIntoScheme;
    }

    public LocalDate getLaunchDate() {
        return launchDate;
    }
}
