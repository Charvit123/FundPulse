package com.fundpulse.inav.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fundpulse.calendar.api.TradingCalendar;
import com.fundpulse.calendar.api.TradingSession;
import com.fundpulse.fund.api.SchemePlans;
import com.fundpulse.fund.api.SchemeProfile;
import com.fundpulse.holdings.api.DisclosedPortfolios;
import com.fundpulse.inav.domain.EstimateJob.Result;
import com.fundpulse.inav.persistence.EstimateRepository;
import com.fundpulse.inav.persistence.EstimateRuns;
import com.fundpulse.inav.persistence.EstimateRuns.Counts;
import com.fundpulse.inav.persistence.EstimateRuns.Status;
import com.fundpulse.marketdata.api.EstimatePrices;
import com.fundpulse.marketdata.api.EstimatePrices.CorporateActions;
import com.fundpulse.marketdata.api.EstimatePrices.Reach;
import com.fundpulse.marketdata.api.EstimatePrices.Snapshot;
import com.fundpulse.sourcing.api.DataProvider;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Failures that a database cannot easily be made to cause. The rest is in IndicativeNavIntegrationTest. */
class EstimateJobTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 24);
    private static final Instant PRICE_TIME = Instant.parse("2026-12-24T05:15:00Z");

    private final SchemePlans schemes = mock(SchemePlans.class);
    private final EstimatePrices prices = mock(EstimatePrices.class);
    private final TradingCalendar calendar = mock(TradingCalendar.class);
    private final EstimateRepository estimates = mock(EstimateRepository.class);
    private final EstimateRuns runs = mock(EstimateRuns.class);
    private final EstimateJob job = new EstimateJob(schemes, mock(DisclosedPortfolios.class), prices, calendar,
            estimates, mock(EstimateRelease.class), runs, Clock.fixed(Instant.parse("2026-12-24T05:31:00Z"), ZoneOffset.UTC));

    @BeforeEach
    void twoFundsWithoutPortfolios() {
        Reach reach = new Reach(new DataProvider("TEST", "Test", true, Duration.ofMinutes(15), Set.of(), null, null),
                PRICE_TIME);
        when(prices.reach()).thenReturn(Optional.of(reach));
        when(prices.read(any(), any())).thenReturn(Optional.of(new Snapshot(reach, Map.of(), Set.of(), Map.of(),
                new CorporateActions(Map.of(), List.of()))));
        when(calendar.holidaysKnownUntil()).thenReturn(LocalDate.of(2027, 12, 31));
        when(calendar.sessionOn(TODAY)).thenReturn(Optional.of(session(TODAY)));
        when(calendar.sessionBefore(TODAY)).thenReturn(Optional.of(session(TODAY.minusDays(1))));
        when(schemes.inCategories(any())).thenReturn(
                List.of(new SchemeProfile(1, true, false), new SchemeProfile(2, true, false)));
        when(runs.start(any(), any(), any(), anyBoolean(), any(), any())).thenReturn(OptionalLong.of(9));
        when(runs.renew(anyLong(), any(), any())).thenReturn(true);
    }

    @Test
    void oneFundThatFailsDoesNotStopTheOthers() {
        doThrow(new IllegalStateException("test")).when(estimates).save(eq(1L), any(), any());

        assertThat(job.run()).isEqualTo(Result.PARTIAL);

        verify(estimates).save(eq(2L), any(), any());
        verify(runs).finish(eq(9L), eq(Status.PARTIAL), eq(new Counts(0, 1, 1)), any(), any());
    }

    @Test
    void stopsWhenAnotherRunHasTakenOver() {
        when(runs.renew(anyLong(), any(), any())).thenReturn(true, false);

        assertThat(job.run()).isEqualTo(Result.FAILED);

        verify(estimates).save(eq(1L), any(), any());
        verify(estimates, never()).save(eq(2L), any(), any());
    }

    /** Otherwise the run would keep its lease, and nothing could be calculated until it ends. */
    @Test
    void finishesARunThatCannotReadItsInput() {
        when(prices.read(any(), any())).thenThrow(new IllegalStateException("test"));

        assertThat(job.run()).isEqualTo(Result.FAILED);

        verify(runs).finish(eq(9L), eq(Status.FAILED), any(), any(), any());
    }

    private static TradingSession session(LocalDate day) {
        Instant midnight = day.atStartOfDay(ZoneOffset.UTC).toInstant();
        return new TradingSession(day, midnight.plus(Duration.ofMinutes(225)), midnight.plus(Duration.ofHours(10)),
                midnight.plus(Duration.ofMinutes(610)));
    }
}
