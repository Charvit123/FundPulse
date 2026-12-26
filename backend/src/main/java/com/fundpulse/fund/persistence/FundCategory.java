package com.fundpulse.fund.persistence;

import jakarta.persistence.Entity;
import java.time.LocalDate;
import org.hibernate.annotations.Immutable;

@Entity
@Immutable
public class FundCategory extends SourcedEntity {

    private String code;
    private String groupName;
    private String name;
    private LocalDate validFrom;
    private LocalDate validTo;

    protected FundCategory() {
    }

    public String getCode() {
        return code;
    }

    /** Null when the source gives no group. */
    public String getGroupName() {
        return groupName;
    }

    public String getName() {
        return name;
    }

    public LocalDate getValidFrom() {
        return validFrom;
    }

    public LocalDate getValidTo() {
        return validTo;
    }
}
