# Database operations

## Existing local configuration

Before requesting credentials, check the main project checkout's ignored
`.env.database`, then the owner's private `~/.config/frameless/operations/`
configuration. Never display values, copy credentials into issues/chat, or commit
these files. Use owner-only directories (0700) and files (0600). Load credentials
in process memory; do not put URI/password values in command arguments.
Vercel production `DATABASE_URL` is a Secret and cannot be copied from its UI.
Do not rotate the database password merely to retrieve it.

## Verification and recovery

Production inspection runs in a read-only transaction. Verify applied Django
migrations and actual public table RLS/grants, rather than assuming migration
files prove deployment. `anon` and `authenticated` must have no direct grants on
application-managed tables; Android uses the Django API.

Before a bulk import or structural change, create a custom-format `pg_dump`
outside the repository with `--no-owner --no-acl` and explicit managed table
selection. For an exact count comparison, keep a repeatable-read, read-only
transaction open, call `pg_export_snapshot()`, pass that snapshot to `pg_dump`,
and collect expected table counts from that transaction. Pass connection fields
through PG environment variables and suppress private connection diagnostics.

Rehearse with `pg_restore --exit-on-error` in an isolated local PostgreSQL
instance, using a private Unix socket and no TCP listener. Create prerequisite
extensions (currently `pg_trgm`) and non-login policy roles (`anon`,
`authenticated`, `service_role`) before restoring. Compare every table's count
against the exported snapshot; stop the temporary instance afterward. This
checks that the archive can be restored; it does not replace checking application
behavior or a real incident recovery plan.

The Free Supabase plan currently has no scheduled project backup. A manual
backup is a point-in-time recovery asset, not an automated backup schedule.
Managed-table dumps exclude Storage object bytes and Firebase data. Keep the
latest verified archive privately, remove obsolete copies after a replacement
is verified, and limit access. A production restore requires a separate,
explicitly reviewed recovery decision. Never rehearse against the shared DB.

## Verification — 2026-12-07

- Live production: migrations through `0021_article_feed_indexes`; 19 app tables
  plus `django_migrations` have RLS and no direct anon/authenticated row grants.
- Storage: no client access policies were present. This keeps client uploads
  closed; image operations use the existing server-side upload process.
- Private custom dump restored locally: 20 tables, 15,531 rows; all counts matched
  the exported snapshot. Archive approximately 4.2 MB, mode 0600. Production data
  was not modified. Evidence and archive stay outside Git.
- Scheduled backups, a separate least-privilege runtime DB role, external
  diagnostic retention and ONE Store signing-key recovery remain operator work;
  none is represented as completed by this verification.
