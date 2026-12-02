# Scaling Temporal for 1 crore (10M) OUTREACH_20_DAY workflows

Status: design discussion, not implemented. Every number below is a starting hypothesis, not a validated sizing. Our load tests only went to 50k workflows on one 4-CPU Docker VM, so the figures for 10M are extrapolations (Little's law plus the measured numbers) and must be proven in a staged load test.

Sources: `load-test/reports/run-numbers-summary.md`, `load-test/reports/baseline-2026-10-22-analysis.md`, `docs/temporal-internals.md`, `workflow-definitions/outreach-20-day.yaml`.

## 1. What the load looks like

- **Workflows:** 10M, each with contacts on Days 1, 4, 7, 10, 15 and 20 (`sendHour: 10` IST).
- **Start burst:** At the 14-54 starts/s we measured, starting 10M takes 2 to 8 days. Starting them in about 3 hours needs about 1,000 starts/s.
- **Contact waves:** All timers fire at 10:00 IST, so there are 6 synchronized waves (Day 1, 4, 7, 10, 15, 20). Each contact costs about 2 workflow tasks and 2 activities (guard read, then send).
- **Storage (from measurements):** about 24 KB per workflow at start, 31-48 KB over its life, about 45 KB of WAL per start. For 10M: about 240 GB at start, 350-480 GB over the campaign, about 450 GB of WAL for the start burst.
- **Visibility:** 10M open workflows means 10M visibility records.

### Two scenarios

| Scenario | Day-1 drain | Contacts/s | Tasks/s (approx.) |
|---|---|---|---|
| A: no spreading | about 1 hour | about 3,000 | about 12,000 |
| B: sends spread over about 4 hours (start batches and per-customer jitter) | about 4 hours | about 700 | about 3,000 |

**Recommendation:** design for B and keep A as headroom. Spreading the load is the cheapest scaling lever, because it removes the 6 herds and cuts the peak to about a quarter.

## 2. What the load tests already show

- Throughput capped at about 60-80 contacts/s at baseline; raising worker concurrency to 400 doubled the peak to 132/s at 20k.
- Temporal server (about 260% CPU) and its Postgres (about 300% CPU) were the busiest parts; the app averaged 6-14% CPU. Everything shared 4 cores. Unconfirmed, but it points at the server and DB, not the app.
- The Temporal DB grows linearly, about 24 KB per workflow.
- The 5k to 50k runs were INCOMPLETE and the `ACT_WHATSAPP_FAILED` error text has not been read yet. Fix that before trusting any larger run.

## 3. Spring Boot apps (one codebase, 3 Deployments)

| Deployment | Role | Pods (B / A) | Size per pod |
|---|---|---|---|
| `orch-api` | REST and Temporal client only, no worker | 3 / 6 | 2 vCPU, 2 GB |
| `orch-workflow-worker` | Runs `YamlWorkflowImpl` only | 3 / 8 | 2 vCPU, 3 GB |
| `orch-activity-worker` | Runs the channel activities | 4 / 12 | 2 vCPU, 2 GB |

- They scale for different reasons: workflow tasks are short CPU work; activities wait on Meta, SMS and email gateways.
- Concurrency check: at 3,000 contacts/s and about 0.3 s per real send, about 900 sends are in flight, plus the 20 ms guard reads. With 400-500 slots per pod, about 8 activity pods carry scenario A; 12 gives headroom.
- Simpler start: two Deployments (API, and one combined worker). Split further when the load test shows contention.

## 4. Task queues (6)

| Queue | Carries |
|---|---|
| `orch-workflow` | Workflow tasks |
| `orch-act-whatsapp` | WhatsApp sends |
| `orch-act-sms` | SMS sends |
| `orch-act-email` | Email sends |
| `orch-act-voice` | Voice or relationship-manager sends |
| `orch-act-guard` | The `balance_maintained` DB check |

- **Why:** a slow or rate-limited channel cannot starve the others, and each queue gets its own rate cap that matches that provider's real limit.
- **WhatsApp is probably the real ceiling.** Meta's per-number limits (believed to be 80 msg/s by default, higher on upgraded tiers; verify) may cap the whole campaign. Infrastructure then only has to match that rate.
- **Partitions (starting guess):** 16 for `orch-workflow`, 8-16 for WhatsApp, 4 each for the rest (default is 4). Tune from schedule-to-start latency.
- **Code impact:** today everything uses `CERN_WORKFLOW_ORCH`. Splitting needs activity options per channel, which is a code change.

## 5. Temporal server services

Temporal's own "Worker" service runs internal housekeeping workflows. It is not our application worker.

| Service | Pods (B / A) | Notes |
|---|---|---|
| Frontend | 3 / 6 | Stateless, behind a load balancer. Raise rate limits for the start burst. |
| History | 8 / 16 | About 4 vCPU, 16 GB each. The busiest tier; owns state and timers. |
| Matching | 4 / 8 | Holds the task queue partitions. |
| Internal worker | 2 / 2 | Housekeeping only. |

- **Shard count:** choose 4096 or 8192 now. It cannot be changed after the cluster is created, and our current compose setup likely runs the default of 4. History pods are limited by shard count.
- **Basis for pod numbers:** our server needed about 2.6 cores for about 80 contacts/s with the DB beside it. Scaling that linearly to 3,000/s gives about 60-70 vCPU of server services, which matches 16 History pods at 4 vCPU plus the others.

## 6. Persistence and visibility

- **Do not use a single Postgres.** Ours used about 3 cores for about 80 contacts/s. Options:
  - Cassandra, 9-12 nodes at RF3 on NVMe (Temporal's usual choice at very high scale).
  - A very large SQL cluster with fast storage and high IOPS.
  - Temporal Cloud, which removes most of this work.
- **Visibility:** Elasticsearch/OpenSearch, 3-5 data nodes, for 10M open workflows. Decide early whether operators search by customer or status.
- **Retention:** keep namespace retention short (for example 1-3 days after close) to limit storage.

## 7. Workflow design levers

- Start the campaign in batches and add per-customer send jitter instead of everyone at exactly 10:00.
- Align activity rate limits with Meta, the SMS gateway, the email gateway and the call centre.
- Give the `contactGuard` read its own DB pool or a read replica, since it runs before most contacts.

## 8. Rollout order

1. Spread the load (batches and jitter).
2. Decide self-hosted vs Temporal Cloud.
3. Fix the shard count and persistence store (neither can change later).
4. Set up Elasticsearch/OpenSearch visibility.
5. Split the task queues and deploy the three Deployments.
6. Load-test at 100k, 1M and 10M on a real multi-node cluster, autoscaling on queue backlog and schedule-to-start latency.
7. Watch timer lateness, schedule-to-start latency, shard lock latency and persistence latency as the success signals.

## 9. Open decisions

- Self-hosted Temporal or Temporal Cloud?
- Cassandra or SQL for persistence?
- Can the sends be spread (start batches, per-customer jitter), and over how long?
- What are the real provider limits (Meta tier, SMS and email gateways, call centre capacity)?
