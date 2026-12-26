package com.fundpulse.fund.persistence;

import com.fundpulse.fund.domain.OptionType;
import com.fundpulse.fund.domain.PlanType;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ManyToOne;
import org.hibernate.annotations.Immutable;

/** One plan and option of a scheme, which is what a scheme code stands for. */
@Entity
@Immutable
public class SchemePlan extends SourcedEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Scheme scheme;
    private String schemeCode;
    private String isin;
    private String isinReinvestment;
    @Enumerated(EnumType.STRING)
    private PlanType planType;
    @Enumerated(EnumType.STRING)
    private OptionType optionType;
    private String sourcePlan;
    private String sourceOption;

    protected SchemePlan() {
    }

    public Scheme getScheme() {
        return scheme;
    }

    public String getSchemeCode() {
        return schemeCode;
    }

    public String getIsin() {
        return isin;
    }

    public String getIsinReinvestment() {
        return isinReinvestment;
    }

    /** Null when the source's text does not say. */
    public PlanType getPlanType() {
        return planType;
    }

    /** Null when the source's text does not fit a known option. */
    public OptionType getOptionType() {
        return optionType;
    }

    public String getSourcePlan() {
        return sourcePlan;
    }

    public String getSourceOption() {
        return sourceOption;
    }

    /** Whether the text is this plan's scheme code or one of its ISINs, in any letter case. */
    public boolean isIdentifiedBy(String text) {
        return schemeCode.equalsIgnoreCase(text)
                || text.equalsIgnoreCase(isin)
                || text.equalsIgnoreCase(isinReinvestment);
    }
}
