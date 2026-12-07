# Account deletion verification

Source: `../features/account-deletion.md`, Android/backend hardening scope.
Preconditions: synthetic accounts A/B, local-password and social-only accounts;
multiple sessions, saved/follow/reaction/view/history rows, public article data;
fake provider claims and clock, no live identity provider, SMTP or production DB.

## Postconditions

- Guest/stale bearer, missing confirmation, invalid types, excessive password
  length and wrong proof fail without erasing anything. Tested by:
  `tests.test_account_deletion.AccountDeletionTests.test_validation_and_guest_never_erase`,
  `tests.test_account_deletion.AccountDeletionTests.test_wrong_password_is_bounded_and_preserves_account`.
- Password and fresh linked-provider deletion commit only the requesting
  account's owned data, including hashed views; all its sessions are revoked,
  public news/analysis and B's rows remain. Tested by:
  `tests.test_account_deletion.AccountDeletionTests.test_password_erases_only_owned_data_and_revokes_all_sessions`,
  `tests.test_account_deletion.AccountDeletionTests.test_linked_provider_can_delete_social_only_account_without_creating_identity`.
- Expired/replayed/wrong-account/wrong-subject/wrong-nonce/revision-stale proofs
  fail; LOGIN/LINK cannot delete and CLOSE cannot login/link. Tested by:
  `tests.test_account_deletion.AccountDeletionTests.test_expiry_and_credential_revision_fail`,
  `tests.test_account_deletion.AccountDeletionTests.test_wrong_nonce_subject_and_other_account_fail`,
  `tests.test_account_deletion.AccountDeletionTests.test_challenges_cannot_cross_login_link_and_close`,
  `tests.test_account_deletion.AccountDeletionTests.test_unlinked_provider_cannot_start_deletion`.
- Erasure failure rolls back earlier deletes. Non-FK account views serialize with
  erasure and cannot be recreated by an already authenticated stale request.
  Tested by: `tests.test_account_deletion.AccountDeletionTests.test_database_failure_rolls_back_all_erasure`,
  `tests.test_auth_security_postgres.AccountDeletionConcurrencyTests.test_view_and_deletion_serialize_without_leaving_anonymous_owned_rows`.
- Android requires explicit confirmation; wrong proof retains credentials,
  provider cancellation is quiet, success clears proof/session and completes
  navigation once; stale bearer triggers ordinary session expiry. Tested by:
  `AuthViewModelTest.deletionRequiresConfirmationAndClearsOnlyAfterSuccess`,
  `AuthViewModelTest.deletionProviderCancellationAndSessionExpiryAreDistinct`,
  `AuthViewModelTest.linkedProviderDeletionUsesDedicatedProofAndCompletesOnce`,
  `AuthRepositoryTest.deletionFailureRetainsCredentialsAndSuccessClearsThem`.
- Confirmation/password and pending-state UI controls behave in both themes.
  Tested by: `AuthOwnershipInstrumentedTest.deletionRequiresExplicitConfirmationAndLocksWhilePending`.
- Private offline Saved cleanup uses the existing account logout path. Tip:
  exercise account deletion end to end on an isolated disposable device account;
  do not delete a real account during release verification.
- Deletion proof travels only in a POST body with the current account bearer.
  Tested by: `NewsApiClientTest.deletionUsesAccountBearerDedicatedChallengeAndEmptySuccess`.
- Auth responses including wrong methods/replays are no-store. Tested by:
  `tests.test_account_deletion.AccountDeletionTests.test_wrong_method_and_success_replay_are_no_store`.
- Passwords/provider proofs never enter telemetry. Tip: retain the existing
  allowlisted event contracts and inspect new UI calls before release; this
  feature adds no telemetry call.

Undefined: provider-console access and external telemetry/backup retention are
operational evidence, not claims made by synthetic account erasure tests. Live
DB boundary and private backup rehearsal are recorded in `docs/database-operations.md`.
