-- temporal-workflow-orch-service - default customers 1001..1006 (local development).
--
-- Run by hand AFTER db/01_schema.sql (scripts/load-data.sh does it). The service never runs this file.
--   docker exec -i cern-v2-postgres psql -U cern -d cern_v2 < db/02_default_customers.sql
--
-- Every customer gets the placeholder mobile number 910000000001. Replace it locally with a real test number to reach a phone; do not commit it.
-- The rows are for today's business date, and only the latest date is read. Re-running on the same day changes nothing.

INSERT INTO cern.daily_non_amb_customers (
    cod_acct_no, business_dt, cod_cust, nam_cust_shrt, cod_cc_brn, cod_prod, eod_balance, mtd_avg_balance,
    required_min_bal, fd_cushion_req, balance_frequency, rbi_class, total_fd_balance, ref_phone_mobile,
    communication_channel, batch_id, batch_date_time, flg_target_customer, flg_communication_triggered,
    flg_sms_sent, flg_email_sent)
SELECT v.acct, CURRENT_DATE, v.cust, v.name, 1, 100, 1000, 1000,
    10000, 0, 'MONTHLY', 'URBAN', 0, '910000000001',
    v.channel, 'LOCAL-SEED', LOCALTIMESTAMP, TRUE, FALSE,
    FALSE, FALSE
FROM (VALUES
    ('ACC1001', 1001, 'Test Customer One', 'VOICE'),
    ('ACC1002', 1002, 'Test Customer Two', 'WHATSAPP'),
    ('ACC1003', 1003, 'Test Customer Three', 'VOICE'),
    ('ACC1004', 1004, 'Test Customer Four', 'WHATSAPP'),
    ('ACC1005', 1005, 'Test Customer Five', 'VOICE'),
    ('ACC1006', 1006, 'Test Customer Six', 'WHATSAPP')
) AS v(acct, cust, name, channel)
ON CONFLICT (cod_acct_no, business_dt) DO NOTHING;
