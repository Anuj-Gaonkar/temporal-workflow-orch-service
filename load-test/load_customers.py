#!/usr/bin/env python3
"""Load fake customers into cern.daily_non_amb_customers for load testing.

Runs by hand, like db/*.sql; the service itself never writes to the table.
Needs only Python 3 and Docker: SQL is piped into `psql` inside the shared Postgres container.

Defaults: 1000 customers, 40% VOICE and 60% WHATSAPP (exact split, shuffled so the two channels
are interleaved), one account each, customer ids from 2000000001 (never colliding with the default 1001..1006),
account numbers LOAD000001.., obviously fake phone numbers. Rows go into the latest business date in the table
(today if it is empty), so they sit in the same batch as the default customers. Idempotent for the same batch
(ON CONFLICT DO NOTHING).

Examples:
  python3 load-test/load_customers.py                    # load 1000 (400 VOICE / 600 WHATSAPP)
  python3 load-test/load_customers.py --dry-run | head   # print the SQL, touch nothing
  python3 load-test/load_customers.py --count 5000 --voice-pct 40
  python3 load-test/load_customers.py --clean            # delete every load-test row
"""
import argparse
import random
import subprocess
import sys


TABLE = "cern.daily_non_amb_customers"
ACCOUNT_PREFIX = "LOAD"  # marks the rows this script owns
FIRST_CUSTOMER = 2000000000  # cod_cust is numeric(10,0)


def build_rows(count, voice_pct, seed):
    voice = round(count * voice_pct / 100)
    channels = ["VOICE"] * voice + ["WHATSAPP"] * (count - voice)
    random.Random(seed).shuffle(channels)
    rows = []
    for i, channel in enumerate(channels, start=1):
        mobile = f"919000{i:06d}"  # obviously fake so a load test never messages a real number
        rows.append((f"{ACCOUNT_PREFIX}{i:06d}", FIRST_CUSTOMER + i, f"Load Customer {i}", mobile, channel))
    return rows


def insert_sql(rows, batch):
    out = ["BEGIN;"]
    for start in range(0, len(rows), batch):
        values = ",\n".join(f"  ('{a}', {c}, '{n}', '{m}', '{ch}')" for a, c, n, m, ch in rows[start:start + batch])
        out.append(f"INSERT INTO {TABLE} (\n"
                   "  cod_acct_no, business_dt, cod_cust, nam_cust_shrt, cod_cc_brn, cod_prod, eod_balance, mtd_avg_balance,\n"
                   "  required_min_bal, fd_cushion_req, balance_frequency, rbi_class, total_fd_balance, ref_phone_mobile,\n"
                   "  communication_channel, batch_id, batch_date_time, flg_target_customer, flg_communication_triggered,\n"
                   "  flg_sms_sent, flg_email_sent)\n"
                   f"SELECT v.acct, COALESCE((SELECT max(business_dt) FROM {TABLE}), CURRENT_DATE), v.cust, v.name, 1, 100,\n"
                   "  1000, 1000, 10000, 0, 'MONTHLY', 'URBAN', 0, v.mobile, v.channel, 'LOAD-TEST', LOCALTIMESTAMP,\n"
                   "  TRUE, FALSE, FALSE, FALSE\n"
                   f"FROM (VALUES\n{values}\n) AS v(acct, cust, name, mobile, channel)\n"
                   "ON CONFLICT (cod_acct_no, business_dt) DO NOTHING;")
    out.append("COMMIT;")
    return "\n".join(out) + "\n"


def run_psql(args, sql):
    cmd = ["docker", "exec", "-i", args.container, "psql", "-v", "ON_ERROR_STOP=1",
           "-U", args.user, "-d", args.db]
    return subprocess.run(cmd, input=sql, text=True, capture_output=True)


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--count", type=int, default=1000, help="number of customers (default 1000)")
    ap.add_argument("--voice-pct", type=float, default=40, help="percent VOICE, rest WHATSAPP (default 40)")
    ap.add_argument("--seed", type=int, default=42, help="shuffle seed, same seed = same layout (default 42)")
    ap.add_argument("--batch", type=int, default=500, help="rows per INSERT statement (default 500)")
    ap.add_argument("--container", default="cern-v2-postgres", help="shared Postgres container name")
    ap.add_argument("--user", default="cern")
    ap.add_argument("--db", default="cern_v2")
    ap.add_argument("--dry-run", action="store_true", help="print the SQL and exit")
    ap.add_argument("--clean", action="store_true", help="delete all load-test rows")
    args = ap.parse_args()

    if not 0 <= args.voice_pct <= 100 or not 1 <= args.count <= 999999:
        sys.exit("invalid arguments: need 1 <= count <= 999999, 0 <= voice-pct <= 100")

    if args.clean:
        sql = f"DELETE FROM {TABLE} WHERE cod_acct_no LIKE '{ACCOUNT_PREFIX}%';\n"
    else:
        sql = insert_sql(build_rows(args.count, args.voice_pct, args.seed), args.batch)

    if args.dry_run:
        print(sql)
        return

    result = run_psql(args, sql)
    if result.returncode != 0:
        sys.exit(f"psql failed:\n{result.stderr or result.stdout}")
    print(result.stdout.strip())

    summary = run_psql(args, f"SELECT business_dt, communication_channel, count(*) FROM {TABLE} GROUP BY 1, 2 ORDER BY 1, 2;\n")
    print("rows in table now (including the default customers):")
    print(summary.stdout.strip())


if __name__ == "__main__":
    main()
