# Chronos

A backend service that schedules one-time and recurring jobs, triggers execution across multiple
concurrent worker instances, and handles failures correctly — without relying on a managed job
queue for dispatch.

## Setup

**Requirements:** Java 17+ (pinned in `pom.xml`), Maven.

```bash
mvn spring-boot:run
```

App runs on `http://localhost:8080`. Uses H2 in-memory DB — no external database needed, data
resets on restart.

- UI: `http://localhost:8080/ui/jobs`
- REST API: `http://localhost:8080/jobs`
- H2 console (inspect tables live): `http://localhost:8080/h2-console`
    - JDBC URL: `jdbc:h2:mem:chronos`, user `sa`, no password

## Example requests

`scheduledTime` must be a full ISO-8601 instant, including the `Z` (or an explicit offset) —
`java.time.Instant` deserializes UTC-anchored timestamps only, deliberately: with multiple worker
instances potentially running on machines in different timezones, an unambiguous instant is what
keeps "when this job fires" consistent regardless of which instance handles the request.

Create a one-time job:
```bash
curl -X POST http://localhost:8080/jobs \
  -H "Content-Type: application/json" \
  -d '{
    "name": "test-job",
    "jobType": "GENERIC_MOCK",
    "payload": "{}",
    "scheduledTime": "2026-08-01T10:00:00Z",
    "priority": 0,
    "maxAttempts": 3
  }'
```

Create a recurring fan-out job with subscribers:
```bash
curl -X POST http://localhost:8080/jobs \
  -H "Content-Type: application/json" \
  -d '{
    "name": "weekly-newsletter",
    "jobType": "NEWSLETTER",
    "payload": "{\"templateId\": 7}",
    "scheduledTime": "2026-08-01T09:00:00Z",
    "recurrence": "0 9 * * 1",
    "priority": 0,
    "maxAttempts": 3,
    "subscribers": ["alice@example.com", "bob@example.com"]
  }'
```

List all jobs:
```bash
curl http://localhost:8080/jobs
```

Get one job:
```bash
curl http://localhost:8080/jobs/1
```

Cancel a job (only while it's still `SCHEDULED`, including while it's claimed and executing —
see "Design decisions" for how that's made safe):
```bash
curl -X POST http://localhost:8080/jobs/1/cancel
```
Returns `204` and sets `status -> CANCELLED` if cancellable, `404` if no such job exists, `409` if
it exists but isn't cancellable (already terminal, already cancelled, or lost a race to a worker
that finished it a moment earlier).

## Schema design

Four tables, deliberately separated by concern rather than one wide `jobs` table:

**`jobs`** — pure schedule definition. `name`, `job_type`, `payload` (JSON), `scheduled_time`,
`recurrence` (cron expression, null = one-time), `priority`, `status`
(`SCHEDULED`/`SUCCESS`/`DEAD`/`CANCELLED`), `attempts`/`max_attempts`, `created_at`/`updated_at`,
and a `version` column (optimistic lock — see "Design decisions"). No lock/ownership *claim* state
lives here; `version` guards against a different kind of conflict (a concurrent `cancel` vs. an
in-flight execution), not against two workers racing for the same job — that's still
`job_claims`' job entirely.

**`job_claims`** — exists only while a job is being processed. `job_id` is the primary key
(not a surrogate id) — that's the actual atomicity mechanism: two workers attempting to insert
the same `job_id` can never both succeed, so exactly one wins the claim. This table stays small
(only in-flight jobs), so claim writes never contend with `jobs` as it grows into millions of
historical rows, and it keeps "who's currently touching this job" separate from "what this job is."

**`execution_log`** — one row per attempt: worker id, timing, outcome, error message. History
lives here, not duplicated as `last_run_status` on `jobs` — that field would just be a query
away and redundant state to keep in sync.

**`job_subscribers`** — recipient list for fan-out job types (e.g. a newsletter). The scheduler
never queries this table; only a job's handler does, internally, at execution time. Also carries
`delivery_status`/`delivered_at`, written by `FanOutMockHandler` per recipient per attempt (see
"Known limitations" for the retry caveat on these two columns).

## How the worker determines which jobs are due

Every worker instance runs the same poll loop independently (`SchedulerWorker.tick()`, default
every 2s, configurable):

1. **Delete expired claims** — any `job_claims` row whose `lease_expires_at` has passed is
   removed first. This is how a crashed worker's job gets released rather than stuck forever.
2. **Query candidates** — `SELECT` from `jobs` where `status = SCHEDULED`, `scheduled_time <= now`,
   and the job has no row in `job_claims`, ordered by `priority DESC, scheduled_time ASC`.
3. **Attempt the claim** — `INSERT` a `job_claims` row for the winning job id. If another worker
   already inserted one for the same id in the gap between step 2 and step 3, this insert fails
   on the primary key and the worker treats it as "lost the race" and does nothing this tick.
4. **Execute** — the winner runs the job's handler (see below), logs the attempt, updates job
   status, and releases the claim (deletes the `job_claims` row) whether it succeeded or failed.

This is the self-implemented substitute for a managed job queue: the primary-key constraint on
`job_claims` gives the same single-winner guarantee a queue's visibility timeout would, without
external infrastructure. `deleteExpired` runs *before* the candidate query specifically — running
it after would let a crashed worker's job sit invisible for a full extra poll cycle.

Multiple worker instances are safe by construction: correctness lives in the database constraint,
not in any in-process lock, so it holds regardless of how many instances are running.

**Note on H2 in-memory and multiple instances:** by default each JVM process gets its own private
in-memory database, so two separately-run `java -jar` processes won't see each other's jobs at
all. To actually test multi-instance behavior, either run H2 in TCP server mode (one shared process,
all instances connect over the network) or point at a real external database — same schema, zero
code change, since all persistence goes through the `JobStore`/`JobClaimStore` interfaces (see
"Design decisions" below). This is a demo-environment limitation, not a design one: with any real
SQL database, multi-instance scaling is straightforward.

## What a job actually does — `job_type` and handlers

`job_type` on a job resolves to a `JobHandler` implementation via a registry
(`Map<String, JobHandler>`, auto-populated from every `JobHandler` Spring bean). The scheduler
never inspects payload content or knows what a job "does" — it only claims, executes via the
registry, and reschedules based on outcome. Adding a new kind of task is a new class implementing
`JobHandler`; nothing in the scheduler, claim, or retry logic changes.

Two handlers ship, both intentionally simulated per the assignment brief ("execution is
simulated"):

- **`GENERIC_MOCK`** (`MockJobHandler`) — sleeps a random 200ms-2s, then fails ~20% of the time.
- **`NEWSLETTER`** (`FanOutMockHandler`) — reads `job_subscribers` for the job and simulates a
  send to each recipient internally. The scheduler triggers this job exactly once; it never knows
  recipients exist. If more than half the simulated sends fail, the whole attempt is marked failed
  and retried — a known trade-off, since that means already-successful recipients get re-sent on
  retry. Per-recipient independent retry would need its own delivery-tracking table; out of scope
  here in favor of the simpler whole-job policy.

In a real deployment, `MockJobHandler`/`FanOutMockHandler` would be replaced by real handlers
(e.g. an actual email sender). The pattern — `job_type` + `JobHandler` + registry — is the
permanent, production-shape part; the mock handlers are temporary tenants of that extension point,
built specifically to satisfy the assignment's "execution is simulated" requirement without real
infrastructure.

## Execution policies

| Case | Behavior |
|---|---|
| Success, one-time job | `status -> SUCCESS`, terminal |
| Success, recurring job | compute next fire time from cron, `attempts` reset to 0, `status -> SCHEDULED` |
| Failure, attempts < max | reschedule same occurrence after backoff (30s / 2m / 5m), `status -> SCHEDULED` |
| Failure, attempts exhausted, one-time | `status -> DEAD`, terminal |
| Failure, attempts exhausted, recurring | log occurrence as failed, reset attempts, advance to the *next* cron occurrence rather than stopping permanently |
| Worker crashes mid-execution | its `job_claims` row expires via `lease_expires_at`; next poll cycle's cleanup deletes it and the job becomes claimable again |
| Cancel requested, job not yet claimed | `status -> CANCELLED`, terminal; the next poll's candidate query filters on `status = SCHEDULED` so it's never picked up |
| Cancel requested, job already claimed/executing | `status -> CANCELLED` wins even though the execution keeps running to completion in the background: `Job` has an optimistic-lock `@Version`, so the executing worker's own completion write is rejected once it sees the row changed underneath it (see "Design decisions"). The attempt's actual outcome is still recorded in `execution_log` (e.g. `SUCCESS`) — only the job's current `status` is protected from being silently reverted. |

A recurring job is designed to never die permanently just because one occurrence failed — that
would defeat the point of "recurring." A one-time job that exhausts retries does terminate (`DEAD`),
since there's no future occurrence to fall back to.

## Design decisions

**Why no managed queue.** The assignment explicitly disallows one for dispatch. The
claim-via-insert pattern on `job_claims` is the self-implemented substitute, described above.

**Why `Job` carries an optimistic-lock `@Version`.** `job_claims` prevents two *workers* from
claiming the same job, but it says nothing about a competing writer that isn't a worker — namely
`POST /jobs/{id}/cancel`, which writes to `jobs` directly and doesn't go through the claim table at
all. Without a version check, cancelling a job that's mid-execution is a classic lost update: the
executing worker loaded its `Job` object before the cancel happened, so its own completion write
(`SUCCESS`/`FAILED`-then-retry/`DEAD`) would silently overwrite `CANCELLED` if it saved after the
cancel committed. `@Version` plus `saveAndFlush` (in `JpaJobStore.save`, so the conflict surfaces at
the call site instead of a deferred flush) turns that into a real, catchable
`ObjectOptimisticLockingFailureException` — `SchedulerWorker` catches it and discards the outcome
instead of persisting it, and `JobRegistryService.cancel` catches the symmetric case (a cancel that
loses to a worker's write that landed a moment earlier) and reports it as not-cancellable rather
than throwing. This was verified directly during development, not just reasoned about: firing
cancel at randomized delays against jobs due immediately reliably reproduced the bug before this
fix (a meaningful fraction of `204` responses ended up `SUCCESS` instead of `CANCELLED`) and
reliably showed zero mismatches after it. That reproduction was manual/ad hoc, not committed as an
automated regression test — a real gap if this were going further than a take-home.

**Why the DB access layer is behind interfaces (`JobStore`, `JobClaimStore`, etc.) rather than
using Spring Data repositories directly everywhere.** Only `store/jpa/*` classes know about JPA;
everything above (dispatch, service, worker, controllers) depends only on the plain interfaces in
`store/`. Swapping to MongoDB later means writing `MongoJobStore implements JobStore` and deleting
the `jpa` package — zero changes anywhere else. One caveat: `JobClaimStore.tryInsert`'s atomicity
guarantee is a relational-DB concept (unique constraint violation = lost the race); a Mongo
implementation would need its own atomic operation (e.g. `findOneAndUpdate` with an uniqueness
guarantee) to preserve the same guarantee.

**Why `JobDispatchQueue` is also an interface, on top of `JobStore`/`JobClaimStore`.** Kept as an
explicit future swap point in case dispatch itself moves to a real queue (Redis, Kafka) at higher
scale. Today `DefaultJobDispatchQueue` is the only implementation and is built entirely from the
store interfaces — it never touches JPA/SQL directly.

**Why `job_claims` is a separate table instead of lock columns on `jobs`.** Claim writes never
contend with `jobs` as it grows into millions of historical rows. Override-vs-wait becomes an
explicit, auditable action (delete the claim row) instead of an update that silently touches a row
other logic also writes.

**Why cron for recurrence instead of a custom format.** No format to invent, document, or defend —
cron is a format every engineer already recognizes.

**Why H2 in-memory.** Fast to demo, zero external setup. Swappable to MySQL/Postgres via
`application.yml` connection string only, since everything is JPA-mapped behind the `JobStore`
interfaces.

**Scalability, without a redesign.** Workers are stateless and horizontally scalable with no
coordination service required — the atomic claim holds regardless of worker count. Two config-only
levers are wired in and real (not aspirational): `chronos.partitioning-enabled` (shard polling by
`job_id % worker_count` to reduce claim contention as worker count grows) and
`chronos.batch-claim-size` (`claimNext` returns up to N due jobs per poll tick instead of one, and
`SchedulerWorker.tick()` runs the whole batch before its next tick). This raises how much backlog
one instance drains per poll cycle, but it's still one job at a time on the scheduling thread —
batching doesn't add in-process thread-pool concurrency, so per-instance throughput is still capped
by total execution time, not just poll interval. MySQL-style claim contention becomes visible past
roughly 500-1000 claim attempts/sec on one table; that's the threshold where a real dispatch queue
(behind the existing `JobDispatchQueue` interface) would be the next step — not built now, since the
assignment prioritizes correctness over completeness, but designed for.

## Package structure

```
com.diyansh.chronos
├── domain/          entities: Job, JobClaim, ExecutionLog, JobSubscriber, JobStatus
├── repository/       Spring Data JPA interfaces
├── store/            persistence-agnostic interfaces (JobStore, JobClaimStore, ...)
│   └── jpa/          the only package that knows about JPA
├── dispatch/          JobDispatchQueue interface + DefaultJobDispatchQueue
├── handler/           JobHandler interface, registry, MockJobHandler, FanOutMockHandler
├── service/           JobRegistryService (register/get/list), JobService (state transitions),
│                      CronExpressionService
├── worker/            SchedulerWorker (the @Scheduled poll loop)
├── api/               REST controller + DTOs
├── web/               Thymeleaf UI controller
└── config/            ChronosProperties
```

## Known limitations

- H2 in-memory is per-JVM-process; see the multi-instance note above.
- Fan-out retry is whole-job, not per-recipient (see `NEWSLETTER` handler notes above).
- Worker index for partitioning is static config, not auto-assigned — adding a worker at runtime
  requires updating each instance's configured index.
- **Per-attempt-per-recipient traceability gap.** `JobSubscriber.deliveryStatus`/`deliveredAt`
  reflect only the most recent attempt. Since fan-out retry is whole-job, a recipient who already
  succeeded on attempt 1 has their record overwritten if a later retry (triggered by other
  recipients failing) happens to fail for them independently — the UI/API then shows `FAILED` for
  someone who may have already received the newsletter. No per-attempt history is kept.
- **No validation ties `subscribers` to fan-out job types.** Nothing stops a caller from POSTing
  `subscribers` on a `GENERIC_MOCK` (or any non-`NEWSLETTER`) job — they're persisted to
  `job_subscribers` but silently never read, since only `FanOutMockHandler` queries that table.
- **`jobType` isn't validated against the handler registry at registration.** `POST /jobs` accepts
  any string and returns `201`; `JobHandlerRegistry.get` only throws once the worker actually tries
  to execute the job, so an unregistered `jobType` silently retries with backoff and eventually goes
  `DEAD` (one-time) rather than being rejected up front. Same shape as the subscribers gap above —
  registration-time input isn't checked against what execution can actually do with it.