-- Demo-only monthly data for admin@nhatro.vn, Jan-Nov 2026.
-- Safe to run again: existing meter readings and invoices are skipped.
-- Run against a local/test PostgreSQL database first; do not point this at production.

BEGIN;

SELECT setseed(0.2026);

CREATE TEMP TABLE _demo_owner ON COMMIT DROP AS
SELECT id AS user_id
FROM users
WHERE email = 'admin@nhatro.vn';

DO $$
BEGIN
    IF (SELECT COUNT(*) FROM _demo_owner) <> 1 THEN
        RAISE EXCEPTION 'Demo account admin@nhatro.vn was not found exactly once.';
    END IF;
END $$;

CREATE TEMP TABLE _demo_contracts ON COMMIT DROP AS
SELECT c.id AS contract_id,
       c.user_id,
       c.room_id,
       r.room_code,
       c.rent_price
FROM contracts c
JOIN rooms r ON r.id = c.room_id AND r.user_id = c.user_id
JOIN _demo_owner u ON u.user_id = c.user_id
WHERE c.status = 'ACTIVE';

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM _demo_contracts) THEN
        RAISE EXCEPTION 'Demo account has no ACTIVE contracts; no data was created.';
    END IF;
    IF (SELECT COUNT(*) FROM services s
        JOIN _demo_owner u ON u.user_id = s.user_id
        WHERE s.is_metered) < 2 THEN
        RAISE EXCEPTION 'Demo account needs at least two metered services (electricity and water).';
    END IF;
END $$;

-- Generate chained meter readings, so each month starts at the prior month's reading.
CREATE TEMP TABLE _demo_meter_plan ON COMMIT DROP AS
WITH raw_usage AS (
    SELECT c.user_id,
           c.room_id,
           s.id AS service_id,
           s.name AS service_name,
           s.unit,
           s.unit_price,
           m.month,
           CASE WHEN s.unit = 'kWh'
                THEN ROUND((80 + RANDOM() * 120)::numeric, 2)
                ELSE ROUND((4 + RANDOM() * 11)::numeric, 2)
           END AS quantity,
           CASE WHEN s.unit = 'kWh' THEN 2300::numeric ELSE 120::numeric END AS initial_value
    FROM _demo_contracts c
    JOIN services s ON s.user_id = c.user_id AND s.is_metered
    CROSS JOIN GENERATE_SERIES(1, 11) AS m(month)
),
running_usage AS (
    SELECT *,
           COALESCE(SUM(quantity) OVER (
               PARTITION BY room_id, service_id
               ORDER BY month ROWS BETWEEN UNBOUNDED PRECEDING AND 1 PRECEDING
           ), 0) AS prior_quantity,
           SUM(quantity) OVER (
               PARTITION BY room_id, service_id
               ORDER BY month ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW
           ) AS cumulative_quantity
    FROM raw_usage
)
SELECT user_id,
       room_id,
       service_id,
       2026 AS year,
       month,
       service_name,
       unit,
       unit_price,
       quantity,
       ROUND(initial_value + prior_quantity, 2) AS old_value,
       ROUND(initial_value + cumulative_quantity, 2) AS new_value
FROM running_usage;

INSERT INTO meter_readings (user_id, room_id, service_id, month, year, old_value, new_value)
SELECT user_id, room_id, service_id, month, year, old_value, new_value
FROM _demo_meter_plan
ON CONFLICT (room_id, service_id, month, year) DO NOTHING;

-- Invoice totals include rent, metered usage, and all fixed services for that owner.
CREATE TEMP TABLE _demo_invoice_plan ON COMMIT DROP AS
WITH meter_totals AS (
    SELECT room_id, month, year, SUM(quantity * unit_price) AS amount
    FROM _demo_meter_plan
    GROUP BY room_id, month, year
),
fixed_totals AS (
    SELECT s.user_id, SUM(s.unit_price) AS amount
    FROM services s
    JOIN _demo_owner u ON u.user_id = s.user_id
    WHERE NOT s.is_metered
    GROUP BY s.user_id
),
base AS (
    SELECT c.contract_id,
           c.user_id,
           c.room_id,
           c.room_code,
           c.rent_price,
           m.month,
           2026 AS year,
           ROUND(c.rent_price + COALESCE(mt.amount, 0) + COALESCE(ft.amount, 0), 0) AS total_amount,
           RANDOM() AS status_roll,
           RANDOM() AS payment_fraction,
           FLOOR(RANDOM() * 16)::integer AS payment_day_offset,
           RANDOM() AS payment_method_roll
    FROM _demo_contracts c
    CROSS JOIN GENERATE_SERIES(1, 11) AS m(month)
    LEFT JOIN meter_totals mt ON mt.room_id = c.room_id AND mt.month = m.month AND mt.year = 2026
    LEFT JOIN fixed_totals ft ON ft.user_id = c.user_id
)
SELECT *,
       CASE
           WHEN month = 11 AND status_roll < 0.30 THEN 'PAID'
           WHEN month = 11 AND status_roll < 0.65 THEN 'PARTIAL'
           WHEN month = 11 THEN 'UNPAID'
           WHEN status_roll < 0.70 THEN 'PAID'
           WHEN status_roll < 0.90 THEN 'PARTIAL'
           ELSE 'UNPAID'
       END AS status
FROM base;

CREATE TEMP TABLE _demo_created_invoices (
    id BIGINT,
    user_id BIGINT,
    contract_id BIGINT,
    month INTEGER,
    year INTEGER
) ON COMMIT DROP;

WITH inserted AS (
    INSERT INTO invoices (user_id, contract_id, month, year, total_amount, status, due_date)
    SELECT user_id,
           contract_id,
           month,
           year,
           total_amount,
           status,
           MAKE_DATE(year, month, 5)
    FROM _demo_invoice_plan
    ON CONFLICT (contract_id, month, year) DO NOTHING
    RETURNING id, user_id, contract_id, month, year
)
INSERT INTO _demo_created_invoices
SELECT id, user_id, contract_id, month, year
FROM inserted;

-- Only add invoice items for invoices created by this run.
INSERT INTO invoice_items (invoice_id, description, quantity, unit_price, amount)
SELECT ci.id,
       FORMAT('Tiền thuê phòng %s - T%s/2026', p.room_code, p.month),
       1,
       p.rent_price,
       p.rent_price
FROM _demo_created_invoices ci
JOIN _demo_invoice_plan p USING (contract_id, month, year)
UNION ALL
SELECT ci.id,
       FORMAT('%s (%s -> %s %s)', m.service_name, m.old_value, m.new_value, m.unit),
       m.quantity,
       m.unit_price,
       m.quantity * m.unit_price
FROM _demo_created_invoices ci
JOIN _demo_invoice_plan p USING (contract_id, month, year)
JOIN _demo_meter_plan m ON m.room_id = p.room_id AND m.month = p.month AND m.year = p.year
UNION ALL
SELECT ci.id,
       s.name,
       1,
       s.unit_price,
       s.unit_price
FROM _demo_created_invoices ci
JOIN _demo_invoice_plan p USING (contract_id, month, year)
JOIN services s ON s.user_id = p.user_id AND NOT s.is_metered;

-- Historical months are mostly paid; the current month has more unpaid/partial invoices.
INSERT INTO payments (invoice_id, amount, method, paid_at)
SELECT ci.id,
       CASE WHEN p.status = 'PAID'
            THEN p.total_amount
            ELSE GREATEST(1, ROUND(p.total_amount * (0.35::numeric + p.payment_fraction::numeric * 0.40::numeric), 0))
       END,
       CASE WHEN p.payment_method_roll < 0.5 THEN 'TRANSFER' ELSE 'CASH' END,
       (LEAST(MAKE_DATE(p.year, p.month, 1) + 5 + p.payment_day_offset, CURRENT_DATE) + TIME '12:00')::timestamptz
FROM _demo_created_invoices ci
JOIN _demo_invoice_plan p USING (contract_id, month, year)
WHERE p.status IN ('PAID', 'PARTIAL');

SELECT COUNT(*) AS invoices_created FROM _demo_created_invoices;
SELECT COUNT(*) AS meter_readings_planned FROM _demo_meter_plan;

COMMIT;
