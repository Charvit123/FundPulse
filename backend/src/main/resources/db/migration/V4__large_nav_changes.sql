-- Every return is checked for a large NAV change within its period. They are rare, so this index stays small.
CREATE INDEX official_nav_large_change ON official_nav (scheme_plan_id, nav_date) WHERE is_current AND large_change;
