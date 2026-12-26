-- Kept beside the weight that the estimate used, so that a contribution can be traced back to the portfolio.
ALTER TABLE estimate_holding ADD COLUMN disclosed_weight NUMERIC(14, 8);
COMMENT ON COLUMN estimate_holding.disclosed_weight IS 'As in the portfolio. Null when it gives none, and for estimates from before this column';
COMMENT ON COLUMN estimate_holding.weight IS 'At the previous close, as a share of the sum of all lines. The contribution is this weight times the return';
