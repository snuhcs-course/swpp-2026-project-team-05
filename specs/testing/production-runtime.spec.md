# Production API runtime and readiness

## Intent

Keep production and preview error responses free of Django debug diagnostics.
Preserve the existing liveness API for app clients and give operators a separate
database-backed readiness signal.

## Preconditions and behavior

- Vercel identifies deployments through its runtime environment. A missing or
  mistyped Django environment label cannot enable debug mode in a deployment.
  Exact platform hostnames and explicitly configured allowed hosts are accepted.
  Production requires its configured Django key and a PostgreSQL URL. The raw
  URI is not exported as a Django setting. A preview
  with a database also requires an explicit key. Local commands can use SQLite.
  Tested by: `tests.test_production_runtime.DeploymentSettingsTests`
- The unauthenticated `GET /api/ready` reads the article table and returns
  HTTP 200 with `{"status":"ready"}` and `Cache-Control: no-store`. An empty
  but migrated table is ready.
  Tested by: `tests.test_production_runtime.ReadinessTests.test_empty_database_is_ready`
- A missing or unavailable database returns HTTP 503 with
  `{"status":"unavailable"}` and `Cache-Control: no-store`. Connection details
  remain out of the HTTP response and readiness log. Other methods are rejected.
  Tested by: `tests.test_production_runtime.ReadinessTests.test_unavailable_database`,
  `tests.test_production_runtime.ReadinessTests.test_rejects_non_get`
- `/api/health` retains the existing liveness and analysis configuration contract.
  Tested by: `tests.test_api.AnalyzeApiTests.test_health`,
  `tests.test_url_analysis_access.UrlAnalysisAccessTests.test_disabled_health_does_not_check_model_configuration`

Readiness does not promise third-party sign-in, mail delivery, image availability,
or future database capacity. Those checks run separately from deterministic CI.
