package com.fundpulse.reconciliation.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fundpulse.MutableClock;
import com.fundpulse.reconciliation.domain.AccuracyReader.FundFigures;
import com.fundpulse.reconciliation.domain.AccuracyReader.FundList;
import com.fundpulse.reconciliation.domain.AccuracyReader.Overview;
import com.fundpulse.reconciliation.domain.AccuracyReader.Query;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AccuracyServiceTest {

    private static final Query ALL = query(null, false);

    private final MutableClock clock = new MutableClock("2026-12-24T14:00:00Z");
    private final AccuracyReader reader = mock(AccuracyReader.class);
    private final AccuracyService service =
            new AccuracyService(reader, new AccuracySettings(Duration.ofSeconds(30)), clock);

    @BeforeEach
    void overview() {
        when(reader.overview(any())).thenReturn(mock(Overview.class));
    }

    @Test
    void oneCalculationServesEveryVisitorForAShortTime() {
        service.overview(ALL);
        clock.set("2026-12-24T14:00:29Z");
        service.overview(ALL);
        verify(reader, times(1)).overview(ALL);

        clock.set("2026-12-24T14:00:30Z");
        service.overview(ALL);
        verify(reader, times(2)).overview(ALL);
    }

    @Test
    void allPagesComeFromOneCalculation() {
        List<FundFigures> funds = List.of(new FundFigures(null, null), new FundFigures(null, null),
                new FundFigures(null, null));
        when(reader.funds(ALL)).thenReturn(new FundList(funds, 3, List.of()));

        assertThat(service.funds(ALL, 0, 2).funds()).isEqualTo(funds.subList(0, 2));
        assertThat(service.funds(ALL, 1, 2).funds()).isEqualTo(funds.subList(2, 3));
        assertThat(service.funds(ALL, 100_000, 100)).isEqualTo(new FundList(List.of(), 3, List.of()));
        verify(reader, times(1)).funds(ALL);
    }

    @Test
    void keepsOnlyApprovedCategories() {
        when(reader.isApproved("large-cap")).thenReturn(true);
        for (String category : new String[] {"large-cap", "large-cap", "invented", "invented"}) {
            service.overview(query(category, false));
        }
        verify(reader, times(1)).overview(query("large-cap", false));
        verify(reader, times(2)).overview(query("invented", false));
    }

    @Test
    void operatorsSeeTheNewestFigures() {
        service.overview(query(null, true));
        service.overview(query(null, true));
        verify(reader, times(2)).overview(query(null, true));
    }

    private static Query query(String category, boolean forOperator) {
        return new Query(EstimateBasis.LAST_INTRADAY, AccuracyPeriod.THREE_MONTHS, category, null, forOperator);
    }
}
