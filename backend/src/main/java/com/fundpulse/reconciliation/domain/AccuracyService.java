package com.fundpulse.reconciliation.domain;

import com.fundpulse.reconciliation.domain.AccuracyReader.FundList;
import com.fundpulse.reconciliation.domain.AccuracyReader.Overview;
import com.fundpulse.reconciliation.domain.AccuracyReader.PlanAccuracy;
import com.fundpulse.reconciliation.domain.AccuracyReader.Query;
import com.fundpulse.shared.api.SharedResult;
import java.time.Clock;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import org.springframework.stereotype.Service;

/**
 * Serves figures over all funds to all visitors from one calculation, because each one reads every result of the
 * period. Without this, a few dozen visitors would use up the database connections of the whole site. It opens no
 * transaction of its own, so that a visitor who waits for the calculation of another holds no connection.
 */
@Service
public class AccuracyService {

    private final AccuracyReader reader;
    private final AccuracySettings settings;
    private final Clock clock;
    /** Few entries: only approved categories and methods with results get one. */
    private final Map<Query, SharedResult<Overview>> overviews = new ConcurrentHashMap<>();
    private final Map<Query, SharedResult<FundList>> lists = new ConcurrentHashMap<>();

    AccuracyService(AccuracyReader reader, AccuracySettings settings, Clock clock) {
        this.reader = reader;
        this.settings = settings;
        this.clock = clock;
    }

    /** Over all funds, each with one plan. Operators always get the newest figures. */
    public Overview overview(Query query) {
        return query.forOperator() ? reader.overview(query) : shared(overviews, query, reader::overview);
    }

    /** One line for each fund with results, sorted by name. */
    public FundList funds(Query query, int page, int size) {
        FundList all = shared(lists, query, reader::funds);
        return new FundList(all.funds().stream().skip((long) page * size).limit(size).toList(), all.total(),
                all.sources());
    }

    /** One plan with every day, newest first. */
    public PlanAccuracy plan(String schemeCode, Query query) {
        return reader.plan(schemeCode, query);
    }

    private <T> T shared(Map<Query, SharedResult<T>> results, Query query, Function<Query, T> work) {
        SharedResult<T> known = results.get(query);
        if (known != null) {
            return known.get();
        }
        // An unknown category has no results, which is quickly found. An unknown method is refused by the reader.
        if (query.category() != null && !reader.isApproved(query.category())) {
            return work.apply(query);
        }
        if (query.method() != null) {
            reader.requireMethod(query.method());
        }
        return results.computeIfAbsent(query,
                key -> new SharedResult<>(() -> work.apply(key), settings.keepFor(), clock)).get();
    }
}
