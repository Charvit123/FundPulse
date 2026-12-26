package com.fundpulse.fund.persistence;

import jakarta.persistence.Entity;
import org.hibernate.annotations.Immutable;

@Entity
@Immutable
public class Amc extends SourcedEntity {

    private String code;
    private String name;
    private String websiteUrl;

    protected Amc() {
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public String getWebsiteUrl() {
        return websiteUrl;
    }
}
