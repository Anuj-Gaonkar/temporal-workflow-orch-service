-- temporal-workflow-orch-service - schema DDL (local development)
--
-- Shared database "cern_v2" (docker compose in the parent folder), schema "cern". The service only READS this table; it
-- never creates, inserts or updates anything. In shared environments the table is owned and loaded by another system.
-- Temporal's own history lives in a separate Postgres container, never here.
--
-- Run by hand (scripts/load-data.sh does this and the next file):
--   docker exec -i cern-v2-postgres psql -U cern -d cern_v2 < db/01_schema.sql
--
-- Idempotent to re-run - every statement is guarded by IF NOT EXISTS. Must match the entity DailyNonAmbCustomer.

CREATE SCHEMA IF NOT EXISTS cern;

-- One row per account per business date.
CREATE TABLE IF NOT EXISTS cern.daily_non_amb_customers (
    cod_acct_no                 TEXT          NOT NULL,
    business_dt                 DATE          NOT NULL,
    cod_cust                    NUMERIC(10,0) NOT NULL,
    nam_cust_shrt               TEXT          NOT NULL,
    cod_cc_brn                  NUMERIC(5,0)  NOT NULL,
    cod_prod                    INTEGER       NOT NULL,
    eod_balance                 NUMERIC(38,6) NOT NULL,
    mtd_avg_balance             NUMERIC(18,2) NOT NULL,
    required_min_bal            BIGINT        NOT NULL,
    fd_cushion_req              DOUBLE PRECISION NOT NULL,
    balance_frequency           TEXT          NOT NULL,
    rbi_class                   TEXT          NOT NULL,
    total_fd_balance            NUMERIC(18,2) NOT NULL,
    ref_phone_mobile            TEXT,
    ref_cust_email              TEXT,
    flg_cust_typ                TEXT,
    cod_group_id                NUMERIC(10,0),
    cod_group                   TEXT,
    txt_group_desc              TEXT,
    flg_hnw                     TEXT,
    flg_managed                 TEXT,
    communication_channel       TEXT          NOT NULL,
    batch_id                    TEXT          NOT NULL,
    batch_date_time             TIMESTAMP     NOT NULL,
    flg_target_customer         BOOLEAN       NOT NULL,
    flg_communication_triggered BOOLEAN       NOT NULL,
    flg_sms_sent                BOOLEAN       NOT NULL,
    flg_email_sent              BOOLEAN       NOT NULL,
    CONSTRAINT daily_non_amb_customers_pkey PRIMARY KEY (cod_acct_no, business_dt)
);

CREATE INDEX IF NOT EXISTS daily_non_amb_customers_dt_cust_idx ON cern.daily_non_amb_customers (business_dt, cod_cust);
