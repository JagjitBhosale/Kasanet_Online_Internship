# Database Migrations Documentation

## Overview

This directory contains versioned SQL migrations for the **OnLineInternship.in** production database schema.
Migrations preserve existing tables and records. Schema additions, widening, and documented nullability changes must be reviewed for backward compatibility before execution.

The central source of truth for base production schema is:
`Database/onlineinternship.sql`

---

## Migration Catalog

| Migration File | Purpose | Impact on Existing Data | Rollback Available |
|---|---|---|---|
| `V001__add_student_indexes.sql` | Adds secondary indexes on `student.email`, `student.phone`, and `student.referalCode` | None (indexes only) | Yes (`ALTER TABLE student DROP INDEX ...`) |
| `V002__create_engineering_year_marks.sql` | Creates `engineering_year_marks` table for storing 1-to-many year-wise engineering scores (First Year, Second Year, Third Year, Final Year) per student | None (new additive table, foreign-keyed to `student.id`) | Yes (`DROP TABLE IF EXISTS engineering_year_marks;`) |
| `V003__create_platform_certificates.sql` | Creates `platform_certificates` for exam name, score, and achievement date, which are not stored by the production `certificate` PDF table | None (new additive table, foreign-keyed to `student.id`) | Yes (`DROP TABLE IF EXISTS platform_certificates;`) |
| `V004__enhance_assignment_management.sql` | Adds master assignment fields, a typed allocation reference, duplicate-allocation protection, and nullable legacy fields with no source in the admin workflow | Preserves existing rows; legacy allocations remain unlinked, and existing assignments default to inactive | Conditional; see rollback instructions in the migration (new metadata is discarded) |
| `V005__add_courses_lectures_videos_schema.sql` | Creates `courses`, `lectures`, `enrollments`, `lecture_progress`, and `video_access_logs` tables with foreign keys linked directly to production `student(id)` and `courses(id)` | None (new additive tables + non-destructive column checks on assignment tables) | Yes (`DROP TABLE IF EXISTS video_access_logs, lecture_progress, enrollments, lectures, courses;`) |
| `V006__add_test_series_schema.sql` | Adds certification series with editable per-series question counts (default 40), typed question banks with isolated answer keys, immutable media references, question-count-based timed attempts, and question/response/key snapshots (MySQL 5.7.8+ for JSON) | New tables and five unpublished series seeds; legacy test tables and rows are untouched | No automatic rollback; retain attempt history and follow a separately reviewed archival plan |

---

## Migration Safety Guidelines

1. **No Table Drops or Truncations**: Migrations must never drop, truncate, or rename existing production tables.
2. **Backward Compatibility**: Existing table names, columns, and primary keys are retained. Any widening or nullability changes must be documented and preserve existing values.
3. **Prefix Indexing**: MySQL `VARCHAR(500)` columns indexed with `(191)` prefix to guarantee full compatibility with InnoDB 767-byte limit under `utf8mb4` as well as `latin1`.
4. **Execution Protocol**:
   - Test on the development/staging MySQL database first.
   - Run during maintenance windows or standard deployment pipelines.
   - Never run raw untracked DDL on production without change documentation.

---

## Applying Migrations

### Local Environment
```bash
mysql -u root -p onlineinternship < Database/migrations/V001__add_student_indexes.sql
mysql -u root -p onlineinternship < Database/migrations/V002__create_engineering_year_marks.sql
mysql -u root -p onlineinternship < Database/migrations/V003__create_platform_certificates.sql
mysql -u root -p onlineinternship < Database/migrations/V004__enhance_assignment_management.sql
mysql -u root -p onlineinternship < Database/migrations/V005__add_courses_lectures_videos_schema.sql
mysql -u root -p onlineinternship < Database/migrations/V006__add_test_series_schema.sql
```

V004 and V005 remain in the migration chain as historical schema changes. The Assignment application module has been removed, but these files and the existing assignment tables are intentionally retained; do not drop tables or delete existing rows as part of this migration.

### CloudJiffy / Remote Production
Log in to the CloudJiffy phpMyAdmin or MySQL CLI console and execute the SQL migration files against the target production database in sequence.
