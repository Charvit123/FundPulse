-- Upstox market data for private use. Its API usage policy: "Market data is for your own private use", no separate
-- exchange licence for that, storing allowed, and no display to other users of a website, free or paid.
-- Prices are requested every few minutes and carry the time of the last trade. The source adds no delay of its own.
INSERT INTO data_provider (code, name, synthetic, declared_delay_minutes, can_store, can_display, can_derive,
                           private_use_only, attribution, evidence_url, reviewed_by, reviewed_on)
VALUES ('UPSTOX', 'Upstox market data, for private use', FALSE, 0, TRUE, TRUE, TRUE, TRUE, 'Prices: Upstox',
        'https://upstox.com/developer/api-documentation/api-usage-policy/', 'Claude (not a legal review)',
        '2026-12-27');

-- For a stock whose events could not be read. It is dated on the day of the attempt, and keeps the stock out of
-- estimates on that day.
ALTER TABLE corporate_action DROP CONSTRAINT corporate_action_kind_check;
ALTER TABLE corporate_action ADD CONSTRAINT corporate_action_kind_check
    CHECK (kind IN ('DIVIDEND', 'SPLIT', 'BONUS', 'RIGHTS', 'DEMERGER', 'OTHER', 'UNREADABLE'));
