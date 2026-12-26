package com.fundpulse.fund.persistence;

import jakarta.persistence.Entity;
import org.hibernate.annotations.Immutable;

@Entity
@Immutable
public class Benchmark extends SourcedEntity {

    private String name;

    protected Benchmark() {
    }

    public String getName() {
        return name;
    }
}
