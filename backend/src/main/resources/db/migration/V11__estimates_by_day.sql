-- The market overview reads all funds of one day. The existing unique index starts with the fund.
CREATE INDEX portfolio_estimate_by_day ON portfolio_estimate (method_version, trade_date, valuation_time);
CREATE INDEX estimate_run_finished ON estimate_run (method_version, valuation_time DESC)
    WHERE status IN ('SUCCEEDED', 'PARTIAL');
