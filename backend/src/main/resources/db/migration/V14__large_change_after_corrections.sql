-- A corrected or late NAV becomes the one before its successor, so the successor's mark is now worked out again then.
-- Marks from before this version are brought up to date once.
COMMENT ON COLUMN official_nav.large_change IS
    'More than 20% away from the current NAV before it. A hint to check it, not a reason to hide it';

UPDATE official_nav n SET large_change = c.large
FROM (SELECT id, coalesce(abs(nav - before) > before * 0.2, FALSE) AS large
      FROM (SELECT id, nav, lag(nav) OVER (PARTITION BY scheme_plan_id ORDER BY nav_date) AS before
            FROM official_nav WHERE is_current) AS navs) c
WHERE n.id = c.id AND n.large_change <> c.large;
