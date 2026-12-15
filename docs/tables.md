# sentinel-store Tables

## Scope

This inventory combines the production Liquibase schema with explicit SQL or test-only tables used by the component. PostgreSQL names are lowercase in the running database unless quoted; Oracle migrations use uppercase names. Logical table names below follow the Liquibase definitions.

## Production Tables

### Dimensions

| Table | Purpose | Create source |
|---|---|---|
| `DIM_MODEL` | Model-code lookup for fact and workflow dimensions. | `src/main/resources/db/changelog/db.changelog-master.xml`, changeset `001-dimensions` |
| `DIM_WORKFLOW` | Workflow-code lookup. | `src/main/resources/db/changelog/db.changelog-master.xml`, changeset `001-dimensions` |
| `DIM_SOURCE` | Legacy/source-system lookup. | `src/main/resources/db/changelog/db.changelog-master.xml`, changeset `001-dimensions` |
| `DIM_ACTION` | Workflow action lookup: CREATE, UPDATE and CLOSE. | `src/main/resources/db/changelog/db.changelog-master.xml`, changeset `001-dimensions` |
| `DIM_PRIORITY` | Priority-code lookup. | `src/main/resources/db/changelog/db.changelog-master.xml`, changeset `001-dimensions` |
| `DIM_CONTRACT_VERSION` | Contract-version lookup. | `src/main/resources/db/changelog/db.changelog-master.xml`, changeset `001-dimensions` |
| `DIM_DATE` | Calendar/business-date surrogate key. | `src/main/resources/db/changelog/db.changelog-master.xml`, changeset `001-dimensions` |
| `DIM_PERSON` | Directory user identity and attributes. | `src/main/resources/db/changelog/db.changelog-master.xml`, changeset `001-dimensions` |

### Feed Facts and Typed Details

| Table | Purpose | Create source |
|---|---|---|
| `FACT_FEED_RECORD` | Canonical feed fact, one version per message/record/version grain. | `src/main/resources/db/changelog/003-feed-record.xml`, changeset `003-feed-record` |
| `DTL_SIGN` | Sign-specific typed detail fields. | `src/main/resources/db/changelog/003-feed-record.xml`, changeset `003-feed-record` |
| `DTL_ALERT` | Alert-specific typed detail fields. | `src/main/resources/db/changelog/003-feed-record.xml`, changeset `003-feed-record` |
| `DTL_BREACH` | Breach-specific typed detail fields. | `src/main/resources/db/changelog/003-feed-record.xml`, changeset `003-feed-record` |
| `CHILD_ALERT_SUBJECT` | Ordered subject UID rows for alert facts. | `src/main/resources/db/changelog/003-feed-record.xml`, changeset `003-feed-record` |
| `CHILD_BREACH_LIMIT` | Ordered limit rows for breach facts. | `src/main/resources/db/changelog/003-feed-record.xml`, changeset `003-feed-record` |
| `FACT_EXTRA_FIELD` | Best-effort extra fields outside typed schemas. | `src/main/resources/db/changelog/003-feed-record.xml`, changeset `003-feed-record` |

### Workflow and Idempotency

| Table | Purpose | Create source |
|---|---|---|
| `CONTROL_EVENT` | Current business event state and latest fact pointer. | `src/main/resources/db/changelog/004-workflow-progress.xml`, changeset `004-workflow-progress` |
| `PROCESSED_MESSAGE` | Delivery identity, record count and overall completion. | `src/main/resources/db/changelog/004-workflow-progress.xml`, changeset `004-workflow-progress` |
| `PROCESSED_RECORD` | Individual completed record indexes for restart and duplicate handling. | `src/main/resources/db/changelog/004-workflow-progress.xml`, changeset `004-workflow-progress` |

### Outcomes and Hospital

| Table | Purpose | Create source |
|---|---|---|
| `OUTCOME_LOG` | Durable per-record or per-envelope processing outcomes. | `src/main/resources/db/changelog/005-outcome-hospital.xml`, changeset `005-outcome-hospital` |
| `HOSPITAL_CASE` | Open Hospital/validation/transaction cases. | `src/main/resources/db/changelog/005-outcome-hospital.xml`, changeset `005-outcome-hospital`; `SOURCE_SYSTEM` and `WORKFLOW_CODE` added by `006-case-routing.xml` |
| `HOSPITAL_CASE_EVENT` | Ordered audit trail of Hospital case actions. | `src/main/resources/db/changelog/005-outcome-hospital.xml`, changeset `005-outcome-hospital` |

## Liquibase Metadata Tables

| Table | Purpose | Creation mechanism |
|---|---|---|
| `DATABASECHANGELOG` | Liquibase-executed changeset history. | Created automatically by Liquibase. |
| `DATABASECHANGELOGLOCK` | Database-wide Liquibase migration lock. | Created automatically by Liquibase. |

Liquibase metadata tables are not declared in a sentinel-store `<createTable>` element. They are present in an application database after Liquibase initializes the changelog.

## Views

Views are SQL database objects but are not tables. They are created by `src/main/resources/db/changelog/007-export-views.xml`:

| View | Purpose |
|---|---|
| `V_OUTCOME_EXPORT` | Outcome export rows. |
| `V_STATE_EXPORT` | Control-event state export rows. |
| `V_HOSPITAL_EXPORT` | Hospital case export and replay state. |

## Test-Only Table

The `WorkflowDatabaseTest` class creates a temporary stand-in case table at test runtime:

| Generated table | Purpose | Create query |
|---|---|---|
| `P3_CASE_<10-character-UUID>` | Stand-in concurrent/duplicate-case behavior for workflow database tests. | `CREATE TABLE <generated-name> (MESSAGE_ID VARCHAR(100) NOT NULL, RECORD_INDEX INTEGER NOT NULL, UNIQUE (MESSAGE_ID, RECORD_INDEX))` |

Source: `src/test/java/com/meridian/sentinel/store/workflow/WorkflowDatabaseTest.java`.

This generated table is test infrastructure, not part of the sentinel-store production schema. It should not be listed as a migration-owned application table.

## Count Summary

| Category | Count |
|---|---:|
| Production application tables | 21 |
| Liquibase metadata tables | 2 |
| Export views, not tables | 3 |
| Test-generated ad hoc tables | 1 pattern |

## Create-Statement Location Summary

| Changelog | Tables created |
|---|---|
| `db.changelog-master.xml` | `DIM_MODEL`, `DIM_WORKFLOW`, `DIM_SOURCE`, `DIM_ACTION`, `DIM_PRIORITY`, `DIM_CONTRACT_VERSION`, `DIM_DATE`, `DIM_PERSON` |
| `003-feed-record.xml` | `FACT_FEED_RECORD`, `DTL_SIGN`, `DTL_ALERT`, `DTL_BREACH`, `CHILD_ALERT_SUBJECT`, `CHILD_BREACH_LIMIT`, `FACT_EXTRA_FIELD` |
| `004-workflow-progress.xml` | `CONTROL_EVENT`, `PROCESSED_MESSAGE`, `PROCESSED_RECORD` |
| `005-outcome-hospital.xml` | `OUTCOME_LOG`, `HOSPITAL_CASE`, `HOSPITAL_CASE_EVENT` |
| `006-case-routing.xml` | No new table; adds `SOURCE_SYSTEM` and `WORKFLOW_CODE` columns to `HOSPITAL_CASE` |
| `007-export-views.xml` | No tables; creates export views |

## Liquibase Entry Point

Run migrations through:

`src/main/resources/db/changelog/db.changelog-master.xml`

The master changelog includes changesets `001-dimensions` through `007-export-views` and is the complete production schema entry point.
