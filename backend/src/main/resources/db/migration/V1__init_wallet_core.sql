-- VibeWallet MVP initial PostgreSQL 18 schema, ledger stored procedures, DB roles, and seed catalogs.
-- All monetary amounts are stored as integer minor units of their currency.

CREATE SCHEMA identity;
CREATE SCHEMA owners;
CREATE SCHEMA kyc;
CREATE SCHEMA wallets;
CREATE SCHEMA ledger;
CREATE SCHEMA pricing;
CREATE SCHEMA operations;
CREATE SCHEMA settlement;
CREATE SCHEMA bank_stub;
CREATE SCHEMA audit;

CREATE TABLE wallets.wallet_currency (
    code varchar(3) PRIMARY KEY CHECK (code ~ '^[A-Z]{3}$'),
    name text NOT NULL,
    minor_unit_scale smallint NOT NULL CHECK (minor_unit_scale BETWEEN 0 AND 4),
    enabled boolean NOT NULL DEFAULT true
);

CREATE TABLE identity.security_role (
    code text PRIMARY KEY CHECK (code IN ('OWNER', 'KYC_OPERATOR', 'PAYMENT_OPERATOR', 'ADMIN', 'INTEGRATION', 'DEMO_OPERATOR')),
    label text NOT NULL,
    description text NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE identity.security_principal (
    id uuid PRIMARY KEY,
    kind text NOT NULL CHECK (kind IN ('HUMAN', 'CLIENT', 'SYSTEM')),
    external_subject text NOT NULL UNIQUE,
    enabled boolean NOT NULL DEFAULT true,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE identity.principal_role_grant (
    principal_id uuid REFERENCES identity.security_principal,
    role text REFERENCES identity.security_role (code),
    granted_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (principal_id, role)
);

CREATE TABLE identity.login_credential (
    principal_id uuid PRIMARY KEY REFERENCES identity.security_principal,
    secret_hash text NOT NULL,
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE identity.login_session (
    token_digest bytea PRIMARY KEY,
    principal_id uuid NOT NULL REFERENCES identity.security_principal,
    created_at timestamptz NOT NULL DEFAULT now(),
    expires_at timestamptz NOT NULL CHECK (expires_at > created_at),
    revoked_at timestamptz
);
CREATE INDEX login_session_principal_idx ON identity.login_session (principal_id);
CREATE INDEX login_session_expiry_idx ON identity.login_session (expires_at);

CREATE TABLE owners.wallet_owner_type (
    id uuid PRIMARY KEY,
    code text NOT NULL UNIQUE,
    label text NOT NULL,
    personal_registration_enabled boolean NOT NULL DEFAULT false,
    enabled boolean NOT NULL DEFAULT true,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE owners.wallet_owner (
    id uuid PRIMARY KEY,
    principal_id uuid NOT NULL UNIQUE REFERENCES identity.security_principal,
    wallet_owner_type_id uuid NOT NULL REFERENCES owners.wallet_owner_type,
    full_name text NOT NULL,
    birth_date date NOT NULL,
    residence_country varchar(2) NOT NULL CHECK (residence_country ~ '^[A-Z]{2}$'),
    residence_address text NOT NULL,
    phone_e164 varchar(16) NOT NULL CHECK (phone_e164 ~ '^[+][1-9][0-9]{1,14}$'),
    wallet_owner_status text NOT NULL CHECK (wallet_owner_status IN ('PENDING_KYC', 'ACTIVE', 'REJECTED', 'FROZEN')),
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE owners.wallet_owner_freeze (
    id uuid PRIMARY KEY,
    wallet_owner_id uuid NOT NULL REFERENCES owners.wallet_owner,
    frozen_by uuid NOT NULL REFERENCES identity.security_principal,
    reason text NOT NULL,
    frozen_at timestamptz NOT NULL DEFAULT now(),
    unfrozen_by uuid REFERENCES identity.security_principal,
    unfrozen_at timestamptz,
    unfreeze_reason text,
    CHECK ((unfrozen_at IS NULL AND unfrozen_by IS NULL AND unfreeze_reason IS NULL) OR
           (unfrozen_at IS NOT NULL AND unfrozen_at >= frozen_at
               AND unfrozen_by IS NOT NULL AND unfreeze_reason IS NOT NULL))
);
CREATE UNIQUE INDEX wallet_owner_active_freeze_idx ON owners.wallet_owner_freeze (wallet_owner_id) WHERE unfrozen_at IS NULL;

CREATE TABLE kyc.kyc_application (
    id uuid PRIMARY KEY,
    wallet_owner_id uuid NOT NULL REFERENCES owners.wallet_owner,
    kyc_application_status text NOT NULL CHECK (kyc_application_status IN ('DRAFT', 'SUBMITTED', 'CHECKING', 'REVIEW', 'APPROVED', 'REJECTED')),
    full_name text NOT NULL,
    birth_date date NOT NULL,
    residence_country varchar(2) NOT NULL,
    residence_address text NOT NULL,
    phone_e164 varchar(16) NOT NULL,
    document_type text NOT NULL,
    document_number_encrypted bytea NOT NULL,
    issuing_place text NOT NULL,
    registration_page_required boolean NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    submitted_at timestamptz
);
CREATE UNIQUE INDEX kyc_application_open_owner_idx ON kyc.kyc_application (wallet_owner_id)
    WHERE kyc_application_status IN ('DRAFT', 'SUBMITTED', 'CHECKING', 'REVIEW');
CREATE INDEX kyc_application_pending_review_idx ON kyc.kyc_application (submitted_at, id) WHERE kyc_application_status = 'REVIEW';

CREATE TABLE kyc.kyc_capture_session (
    id uuid PRIMARY KEY,
    kyc_application_id uuid NOT NULL REFERENCES kyc.kyc_application,
    challenge text NOT NULL UNIQUE,
    created_at timestamptz NOT NULL DEFAULT now(),
    expires_at timestamptz NOT NULL CHECK (expires_at > created_at),
    completed_at timestamptz,
    UNIQUE (id, kyc_application_id)
);

CREATE TABLE kyc.kyc_capture_artifact (
    kyc_application_id uuid REFERENCES kyc.kyc_application,
    kind text CHECK (kind IN ('DOCUMENT_FRONT', 'DOCUMENT_REGISTRATION', 'SELFIE_WITH_DOCUMENT', 'LIVENESS_EVIDENCE')),
    kyc_capture_session_id uuid NOT NULL,
    object_key text NOT NULL UNIQUE,
    media_type text NOT NULL,
    byte_count bigint NOT NULL CHECK (byte_count > 0),
    content_digest bytea NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (kyc_application_id, kind),
    FOREIGN KEY (kyc_capture_session_id, kyc_application_id) REFERENCES kyc.kyc_capture_session (id, kyc_application_id)
);

CREATE TABLE kyc.kyc_check_result (
    id uuid PRIMARY KEY,
    kyc_application_id uuid NOT NULL REFERENCES kyc.kyc_application,
    check_type text NOT NULL CHECK (check_type IN ('FORM_MATCH', 'FACE_MATCH', 'SELFIE_DOCUMENT_MATCH',
        'IMAGE_INTEGRITY', 'LIVENESS', 'REGISTRY_IDENTITY', 'REGISTRY_DOCUMENT', 'REGISTRY_WATCHLIST')),
    attempt integer NOT NULL CHECK (attempt > 0),
    outcome text NOT NULL CHECK (outcome IN ('PASS', 'FAIL', 'UNCERTAIN', 'UNAVAILABLE')),
    adapter_code text NOT NULL,
    evidence_reference text,
    reason_code text,
    checked_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (kyc_application_id, check_type, attempt)
);

CREATE TABLE kyc.kyc_decision (
    kyc_application_id uuid PRIMARY KEY REFERENCES kyc.kyc_application,
    outcome text NOT NULL CHECK (outcome IN ('APPROVED', 'REJECTED')),
    origin text NOT NULL CHECK (origin IN ('AUTOMATIC', 'MANUAL')),
    actor_id uuid NOT NULL REFERENCES identity.security_principal,
    reason text NOT NULL,
    decided_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE kyc.simulated_registry_person (
    id uuid PRIMARY KEY,
    full_name text NOT NULL,
    birth_date date NOT NULL,
    country_code varchar(2) NOT NULL,
    residence_address text NOT NULL
);

CREATE TABLE kyc.simulated_registry_identity_document (
    id uuid PRIMARY KEY,
    person_id uuid NOT NULL REFERENCES kyc.simulated_registry_person,
    document_type text NOT NULL,
    document_number text NOT NULL,
    issuing_place text NOT NULL,
    status text NOT NULL CHECK (status IN ('VALID', 'INVALID')),
    UNIQUE (document_type, document_number)
);

CREATE TABLE kyc.simulated_watchlist_entry (
    person_id uuid REFERENCES kyc.simulated_registry_person,
    category text CHECK (category IN ('TERRORISM', 'EXTREMISM', 'OTHER')),
    PRIMARY KEY (person_id, category)
);

CREATE TABLE wallets.wallet (
    id uuid PRIMARY KEY,
    wallet_number varchar(32) NOT NULL UNIQUE,
    wallet_owner_id uuid NOT NULL REFERENCES owners.wallet_owner,
    currency_code varchar(3) NOT NULL REFERENCES wallets.wallet_currency,
    created_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (id, currency_code)
);
CREATE INDEX wallet_by_owner_idx ON wallets.wallet (wallet_owner_id, id);

CREATE TABLE ledger.ledger_account (
    id uuid PRIMARY KEY,
    currency_code varchar(3) NOT NULL REFERENCES wallets.wallet_currency,
    wallet_id uuid,
    purpose text NOT NULL CHECK (purpose IN ('WALLET_AVAILABLE', 'WALLET_RESERVED', 'FX_POSITION',
        'FEE_INCOME', 'BANK_CLEARING')),
    system_shard smallint,
    created_at timestamptz NOT NULL DEFAULT now(),
    CHECK (
        (purpose IN ('WALLET_AVAILABLE', 'WALLET_RESERVED') AND wallet_id IS NOT NULL AND system_shard IS NULL)
        OR (purpose NOT IN ('WALLET_AVAILABLE', 'WALLET_RESERVED') AND wallet_id IS NULL
            AND system_shard IS NOT NULL AND system_shard >= 0)
    ),
    FOREIGN KEY (wallet_id, currency_code) REFERENCES wallets.wallet (id, currency_code),
    UNIQUE (id, currency_code),
    UNIQUE (id, purpose)
);
CREATE UNIQUE INDEX ledger_account_wallet_purpose_idx ON ledger.ledger_account (wallet_id, purpose) WHERE wallet_id IS NOT NULL;
CREATE UNIQUE INDEX ledger_account_system_purpose_idx ON ledger.ledger_account (currency_code, purpose, system_shard)
    WHERE wallet_id IS NULL;

CREATE TABLE ledger.ledger_account_balance (
    ledger_account_id uuid PRIMARY KEY,
    purpose text NOT NULL,
    balance_minor bigint NOT NULL DEFAULT 0,
    FOREIGN KEY (ledger_account_id, purpose) REFERENCES ledger.ledger_account (id, purpose),
    CHECK (purpose NOT IN ('WALLET_AVAILABLE', 'WALLET_RESERVED') OR balance_minor >= 0)
);

CREATE TABLE pricing.operation_fee_rate (
    id uuid PRIMARY KEY,
    operation_type text NOT NULL CHECK (operation_type IN ('PAYOUT', 'CROSS_OWNER_TRANSFER')),
    rate_bps integer NOT NULL CHECK (rate_bps BETWEEN 0 AND 10000),
    effective_at timestamptz NOT NULL,
    created_by uuid NOT NULL REFERENCES identity.security_principal,
    created_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (operation_type, effective_at)
);

CREATE TABLE pricing.bank_payout_review_policy (
    id uuid PRIMARY KEY,
    currency_code varchar(3) NOT NULL REFERENCES wallets.wallet_currency,
    threshold_minor bigint CHECK (threshold_minor > 0),
    effective_at timestamptz NOT NULL,
    created_by uuid NOT NULL REFERENCES identity.security_principal,
    UNIQUE (currency_code, effective_at)
);

CREATE TABLE settlement.supported_country (
    code varchar(2) PRIMARY KEY CHECK (code ~ '^[A-Z]{2}$'),
    name text NOT NULL,
    default_currency_code varchar(3) NOT NULL REFERENCES wallets.wallet_currency (code),
    enabled boolean NOT NULL DEFAULT true,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE settlement.external_bank (
    id uuid PRIMARY KEY,
    country_code varchar(2) NOT NULL REFERENCES settlement.supported_country (code),
    bank_code text NOT NULL,
    name text NOT NULL,
    enabled boolean NOT NULL DEFAULT true,
    UNIQUE (country_code, bank_code)
);

CREATE TABLE settlement.external_bank_account (
    id uuid PRIMARY KEY,
    bank_id uuid NOT NULL REFERENCES settlement.external_bank,
    wallet_owner_id uuid REFERENCES owners.wallet_owner,
    kind text NOT NULL CHECK (kind IN ('LICENSEE', 'BENEFICIARY')),
    currency_code varchar(3) NOT NULL REFERENCES wallets.wallet_currency,
    account_reference_encrypted bytea NOT NULL,
    account_display_suffix varchar(8) NOT NULL,
    enabled boolean NOT NULL DEFAULT true,
    created_at timestamptz NOT NULL DEFAULT now(),
    CHECK ((kind = 'LICENSEE' AND wallet_owner_id IS NULL) OR (kind = 'BENEFICIARY' AND wallet_owner_id IS NOT NULL)),
    UNIQUE (id, currency_code)
);
CREATE INDEX external_bank_account_wallet_owner_idx ON settlement.external_bank_account (wallet_owner_id, id);

CREATE TABLE settlement.settlement_counterparty (
    id uuid PRIMARY KEY,
    label text NOT NULL,
    settlement_bank_account_id uuid NOT NULL UNIQUE REFERENCES settlement.external_bank_account,
    enabled boolean NOT NULL DEFAULT true,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE settlement.payment_provider (
    id uuid PRIMARY KEY,
    code text NOT NULL UNIQUE,
    name text NOT NULL,
    adapter_code text NOT NULL,
    settings jsonb NOT NULL DEFAULT '{}',
    secret_reference text,
    enabled boolean NOT NULL DEFAULT true,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE settlement.payout_route (
    id uuid PRIMARY KEY,
    label text NOT NULL,
    enabled boolean NOT NULL DEFAULT true,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE settlement.payout_route_version (
    payout_route_id uuid REFERENCES settlement.payout_route,
    revision integer CHECK (revision > 0),
    payment_provider_id uuid NOT NULL REFERENCES settlement.payment_provider,
    settlement_counterparty_id uuid NOT NULL REFERENCES settlement.settlement_counterparty,
    currency_code varchar(3) NOT NULL REFERENCES wallets.wallet_currency,
    route_type text NOT NULL CHECK (route_type IN ('SAME_BANK', 'DOMESTIC_INTERBANK')),
    priority integer NOT NULL CHECK (priority >= 0),
    cron_expression text NOT NULL,
    time_zone text NOT NULL,
    max_batch_size integer NOT NULL CHECK (max_batch_size > 0),
    status_timeout_seconds integer NOT NULL CHECK (status_timeout_seconds > 0),
    created_by uuid NOT NULL REFERENCES identity.security_principal,
    created_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (payout_route_id, revision)
);

CREATE TABLE settlement.payout_route_destination_bank (
    payout_route_id uuid,
    payout_route_revision integer,
    bank_id uuid REFERENCES settlement.external_bank,
    PRIMARY KEY (payout_route_id, payout_route_revision, bank_id),
    FOREIGN KEY (payout_route_id, payout_route_revision) REFERENCES settlement.payout_route_version (payout_route_id, revision)
);

CREATE TABLE settlement.payout_route_schedule (
    payout_route_id uuid,
    payout_route_revision integer,
    next_run_at timestamptz NOT NULL,
    PRIMARY KEY (payout_route_id, payout_route_revision),
    FOREIGN KEY (payout_route_id, payout_route_revision) REFERENCES settlement.payout_route_version (payout_route_id, revision)
);
CREATE INDEX payout_route_schedule_due_idx ON settlement.payout_route_schedule (next_run_at);

CREATE TABLE pricing.operation_quote (
    id uuid PRIMARY KEY,
    wallet_owner_id uuid NOT NULL REFERENCES owners.wallet_owner,
    operation_type text NOT NULL CHECK (operation_type IN ('TRANSFER', 'PAYOUT', 'FX')),
    source_wallet_id uuid NOT NULL,
    source_currency varchar(3) NOT NULL,
    source_amount_minor bigint NOT NULL CHECK (source_amount_minor > 0),
    target_wallet_id uuid REFERENCES wallets.wallet,
    beneficiary_bank_account_id uuid REFERENCES settlement.external_bank_account,
    target_currency varchar(3) NOT NULL REFERENCES wallets.wallet_currency,
    target_amount_minor bigint NOT NULL CHECK (target_amount_minor > 0),
    operation_fee_rate_id uuid REFERENCES pricing.operation_fee_rate,
    fee_amount_minor bigint NOT NULL CHECK (fee_amount_minor >= 0),
    fx_rate numeric(30, 15) CHECK (fx_rate > 0),
    fx_source_reference text,
    created_at timestamptz NOT NULL DEFAULT now(),
    expires_at timestamptz NOT NULL CHECK (expires_at > created_at),
    FOREIGN KEY (source_wallet_id, source_currency) REFERENCES wallets.wallet (id, currency_code),
    CHECK ((operation_type = 'PAYOUT' AND beneficiary_bank_account_id IS NOT NULL AND target_wallet_id IS NULL)
        OR (operation_type IN ('TRANSFER', 'FX') AND beneficiary_bank_account_id IS NULL AND target_wallet_id IS NOT NULL)),
    CHECK ((operation_type = 'FX' AND fx_rate IS NOT NULL AND source_currency <> target_currency)
        OR (operation_type IN ('TRANSFER', 'PAYOUT') AND fx_rate IS NULL AND source_currency = target_currency))
);

CREATE TABLE operations.monetary_operation (
    id uuid PRIMARY KEY,
    wallet_owner_id uuid NOT NULL REFERENCES owners.wallet_owner,
    operation_type text NOT NULL CHECK (operation_type IN ('TRANSFER', 'FX', 'DEPOSIT', 'PAYOUT', 'BANK_RETURN')),
    operation_state text NOT NULL CHECK (operation_state IN ('ACCEPTED', 'PENDING_APPROVAL', 'READY', 'PAUSED',
        'DISPATCHING', 'AWAITING_PROVIDER', 'INVESTIGATION', 'SUCCEEDED', 'FAILED', 'CANCELLED')),
    source_wallet_id uuid REFERENCES wallets.wallet,
    target_wallet_id uuid REFERENCES wallets.wallet,
    currency_code varchar(3) NOT NULL REFERENCES wallets.wallet_currency,
    principal_amount_minor bigint NOT NULL CHECK (principal_amount_minor > 0),
    fee_amount_minor bigint NOT NULL CHECK (fee_amount_minor >= 0),
    operation_quote_id uuid UNIQUE REFERENCES pricing.operation_quote,
    requested_by uuid NOT NULL REFERENCES identity.security_principal,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    finished_at timestamptz,
    CHECK ((operation_state IN ('SUCCEEDED', 'FAILED', 'CANCELLED')) = (finished_at IS NOT NULL))
);
CREATE INDEX monetary_operation_wallet_owner_history_idx ON operations.monetary_operation (wallet_owner_id, created_at DESC, id DESC);
CREATE INDEX monetary_operation_source_wallet_history_idx ON operations.monetary_operation (source_wallet_id, created_at DESC, id DESC);
CREATE INDEX monetary_operation_target_wallet_history_idx ON operations.monetary_operation (target_wallet_id, created_at DESC, id DESC);

CREATE TABLE operations.operation_idempotency_key (
    principal_id uuid REFERENCES identity.security_principal,
    idempotency_key varchar(160),
    request_fingerprint bytea NOT NULL,
    monetary_operation_id uuid NOT NULL UNIQUE REFERENCES operations.monetary_operation,
    created_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (principal_id, idempotency_key)
);

CREATE TABLE operations.operation_state_transition (
    monetary_operation_id uuid REFERENCES operations.monetary_operation,
    sequence_no integer CHECK (sequence_no > 0),
    previous_operation_state text,
    new_operation_state text NOT NULL,
    actor_id uuid NOT NULL REFERENCES identity.security_principal,
    reason_code text NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (monetary_operation_id, sequence_no)
);

CREATE TABLE operations.wallet_funds_reservation (
    monetary_operation_id uuid PRIMARY KEY REFERENCES operations.monetary_operation,
    wallet_id uuid NOT NULL,
    currency_code varchar(3) NOT NULL,
    reserved_principal_amount_minor bigint NOT NULL CHECK (reserved_principal_amount_minor > 0),
    reserved_fee_amount_minor bigint NOT NULL CHECK (reserved_fee_amount_minor >= 0),
    reservation_state text NOT NULL CHECK (reservation_state IN ('ACTIVE', 'CAPTURED', 'RELEASED')),
    created_at timestamptz NOT NULL DEFAULT now(),
    closed_at timestamptz,
    CHECK ((reservation_state = 'ACTIVE') = (closed_at IS NULL)),
    FOREIGN KEY (wallet_id, currency_code) REFERENCES wallets.wallet (id, currency_code)
);
CREATE INDEX wallet_funds_reservation_active_wallet_idx ON operations.wallet_funds_reservation (wallet_id) WHERE reservation_state = 'ACTIVE';

CREATE TABLE operations.payout_suspension (
    monetary_operation_id uuid REFERENCES operations.monetary_operation,
    wallet_owner_freeze_id uuid REFERENCES owners.wallet_owner_freeze,
    previous_operation_state text NOT NULL,
    paused_at timestamptz NOT NULL DEFAULT now(),
    resolved_by uuid REFERENCES identity.security_principal,
    resolved_at timestamptz,
    suspension_resolution text CHECK (suspension_resolution IN ('RESUME', 'CANCEL')),
    PRIMARY KEY (monetary_operation_id, wallet_owner_freeze_id),
    CHECK ((suspension_resolution IS NULL AND resolved_by IS NULL AND resolved_at IS NULL)
        OR (suspension_resolution IS NOT NULL AND resolved_by IS NOT NULL AND resolved_at IS NOT NULL))
);

CREATE TABLE operations.operation_investigation (
    id uuid PRIMARY KEY,
    monetary_operation_id uuid NOT NULL REFERENCES operations.monetary_operation,
    assigned_to uuid REFERENCES identity.security_principal,
    reason_code text NOT NULL,
    opened_at timestamptz NOT NULL DEFAULT now(),
    closed_at timestamptz,
    resolution text,
    CHECK ((closed_at IS NULL) = (resolution IS NULL))
);
CREATE UNIQUE INDEX operation_investigation_open_idx ON operations.operation_investigation (monetary_operation_id) WHERE closed_at IS NULL;

CREATE TABLE operations.operation_investigation_note (
    id uuid PRIMARY KEY,
    operation_investigation_id uuid NOT NULL REFERENCES operations.operation_investigation,
    author_id uuid NOT NULL REFERENCES identity.security_principal,
    note text NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE ledger.journal_transaction (
    id uuid PRIMARY KEY,
    monetary_operation_id uuid NOT NULL REFERENCES operations.monetary_operation,
    stage text NOT NULL CHECK (stage IN ('RESERVE', 'RELEASE', 'CAPTURE', 'POST', 'RETURN')),
    created_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (monetary_operation_id, stage)
);

CREATE TABLE ledger.ledger_posting (
    journal_transaction_id uuid REFERENCES ledger.journal_transaction,
    line_no smallint CHECK (line_no > 0),
    ledger_account_id uuid NOT NULL,
    currency_code varchar(3) NOT NULL,
    posting_direction text NOT NULL CHECK (posting_direction IN ('DEBIT', 'CREDIT')),
    posting_amount_minor bigint NOT NULL CHECK (posting_amount_minor > 0),
    PRIMARY KEY (journal_transaction_id, line_no),
    FOREIGN KEY (ledger_account_id, currency_code) REFERENCES ledger.ledger_account (id, currency_code)
);
CREATE INDEX ledger_posting_account_idx ON ledger.ledger_posting (ledger_account_id, journal_transaction_id);

CREATE TABLE settlement.bank_deposit (
    monetary_operation_id uuid PRIMARY KEY REFERENCES operations.monetary_operation,
    payment_provider_id uuid NOT NULL REFERENCES settlement.payment_provider,
    settlement_bank_account_id uuid NOT NULL REFERENCES settlement.external_bank_account,
    deposit_reference text NOT NULL UNIQUE,
    provider_payment_id text,
    UNIQUE (payment_provider_id, provider_payment_id)
);

CREATE TABLE settlement.bank_payout (
    monetary_operation_id uuid PRIMARY KEY REFERENCES operations.monetary_operation,
    payout_route_id uuid NOT NULL,
    payout_route_revision integer NOT NULL,
    beneficiary_bank_account_id uuid NOT NULL REFERENCES settlement.external_bank_account,
    bank_payout_review_policy_id uuid REFERENCES pricing.bank_payout_review_policy,
    provider_dispatch_reference uuid NOT NULL UNIQUE,
    ready_at timestamptz,
    FOREIGN KEY (payout_route_id, payout_route_revision) REFERENCES settlement.payout_route_version (payout_route_id, revision),
    UNIQUE (monetary_operation_id, payout_route_id, payout_route_revision)
);
CREATE INDEX bank_payout_ready_for_dispatch_idx ON settlement.bank_payout (payout_route_id, payout_route_revision, ready_at, monetary_operation_id)
    WHERE ready_at IS NOT NULL;

CREATE TABLE settlement.payout_dispatch_run (
    id uuid PRIMARY KEY,
    payout_route_id uuid NOT NULL,
    payout_route_revision integer NOT NULL,
    kind text NOT NULL CHECK (kind IN ('SCHEDULED', 'MANUAL')),
    scheduled_for timestamptz,
    run_key text NOT NULL,
    requested_by uuid NOT NULL REFERENCES identity.security_principal,
    created_at timestamptz NOT NULL DEFAULT now(),
    CHECK ((kind = 'SCHEDULED') = (scheduled_for IS NOT NULL)),
    UNIQUE (payout_route_id, payout_route_revision, run_key),
    UNIQUE (id, payout_route_id, payout_route_revision),
    FOREIGN KEY (payout_route_id, payout_route_revision) REFERENCES settlement.payout_route_version (payout_route_id, revision)
);

CREATE TABLE settlement.payout_batch (
    id uuid PRIMARY KEY,
    payout_dispatch_run_id uuid NOT NULL,
    payout_route_id uuid NOT NULL,
    payout_route_revision integer NOT NULL,
    sequence_no integer NOT NULL CHECK (sequence_no > 0),
    batch_dispatch_status text NOT NULL CHECK (batch_dispatch_status IN ('QUEUED', 'STARTED', 'AWAITING_PROVIDER', 'DONE', 'SKIPPED')),
    external_batch_id text,
    created_at timestamptz NOT NULL DEFAULT now(),
    started_at timestamptz,
    UNIQUE (payout_dispatch_run_id, sequence_no),
    UNIQUE (id, payout_route_id, payout_route_revision),
    FOREIGN KEY (payout_dispatch_run_id, payout_route_id, payout_route_revision) REFERENCES settlement.payout_dispatch_run (id, payout_route_id, payout_route_revision)
);

CREATE TABLE settlement.payout_batch_item (
    payout_batch_id uuid,
    bank_payout_id uuid,
    payout_route_id uuid NOT NULL,
    payout_route_revision integer NOT NULL,
    authorized_at timestamptz,
    skipped_at timestamptz,
    provider_item_id text,
    PRIMARY KEY (payout_batch_id, bank_payout_id),
    FOREIGN KEY (payout_batch_id, payout_route_id, payout_route_revision) REFERENCES settlement.payout_batch (id, payout_route_id, payout_route_revision),
    FOREIGN KEY (bank_payout_id, payout_route_id, payout_route_revision) REFERENCES settlement.bank_payout (monetary_operation_id, payout_route_id, payout_route_revision),
    CHECK (authorized_at IS NULL OR skipped_at IS NULL)
);
CREATE UNIQUE INDEX payout_batch_item_current_payout_idx ON settlement.payout_batch_item (bank_payout_id) WHERE skipped_at IS NULL;

CREATE TABLE settlement.bank_return_request (
    monetary_operation_id uuid PRIMARY KEY REFERENCES operations.monetary_operation,
    original_monetary_operation_id uuid NOT NULL REFERENCES operations.monetary_operation,
    reason text NOT NULL,
    provider_request_reference uuid NOT NULL UNIQUE,
    provider_return_id text,
    CHECK (original_monetary_operation_id <> monetary_operation_id)
);

CREATE TABLE settlement.payment_provider_event (
    id uuid PRIMARY KEY,
    payment_provider_id uuid NOT NULL REFERENCES settlement.payment_provider,
    external_event_id text NOT NULL,
    monetary_operation_id uuid REFERENCES operations.monetary_operation,
    provider_object_reference text NOT NULL,
    provider_batch_reference text,
    outcome text NOT NULL CHECK (outcome IN ('PENDING', 'SUCCEEDED', 'FAILED', 'UNKNOWN')),
    confirmed_amount_minor bigint CHECK (confirmed_amount_minor > 0),
    confirmed_currency_code varchar(3) REFERENCES wallets.wallet_currency,
    reason_code text,
    received_at timestamptz NOT NULL DEFAULT now(),
    applied_at timestamptz,
    CHECK ((confirmed_amount_minor IS NULL) = (confirmed_currency_code IS NULL)),
    CHECK (outcome <> 'SUCCEEDED' OR confirmed_amount_minor IS NOT NULL),
    UNIQUE (payment_provider_id, external_event_id)
);
CREATE INDEX payment_provider_event_unapplied_idx ON settlement.payment_provider_event (received_at, id) WHERE applied_at IS NULL;

CREATE TABLE operations.workflow_task (
    id uuid PRIMARY KEY,
    task_type text NOT NULL CHECK (task_type IN ('KYC_CHECK', 'BANK_POLL', 'SEND_BATCH',
        'BANK_RETURN', 'PROCESS_PROVIDER_EVENT', 'CREATE_DEPOSIT', 'INVESTIGATE_TIMEOUT')),
    monetary_operation_id uuid REFERENCES operations.monetary_operation,
    kyc_application_id uuid REFERENCES kyc.kyc_application,
    payout_batch_id uuid REFERENCES settlement.payout_batch,
    payment_provider_event_id uuid REFERENCES settlement.payment_provider_event,
    dedup_key text NOT NULL UNIQUE,
    available_at timestamptz NOT NULL,
    lease_until timestamptz,
    lease_token uuid,
    attempt integer NOT NULL DEFAULT 0 CHECK (attempt >= 0),
    last_error_code text,
    completed_at timestamptz,
    CHECK ((lease_until IS NULL) = (lease_token IS NULL)),
    CHECK (num_nonnulls(monetary_operation_id, kyc_application_id, payout_batch_id, payment_provider_event_id) = 1),
    CHECK (CASE task_type
        WHEN 'KYC_CHECK' THEN kyc_application_id IS NOT NULL
        WHEN 'SEND_BATCH' THEN payout_batch_id IS NOT NULL
        WHEN 'PROCESS_PROVIDER_EVENT' THEN payment_provider_event_id IS NOT NULL
        ELSE monetary_operation_id IS NOT NULL END)
);
CREATE INDEX workflow_task_pending_idx ON operations.workflow_task (available_at, id) WHERE completed_at IS NULL;

CREATE TABLE bank_stub.simulated_bank_account_balance (
    bank_account_id uuid PRIMARY KEY,
    currency_code varchar(3) NOT NULL,
    balance_minor bigint NOT NULL CHECK (balance_minor >= 0),
    FOREIGN KEY (bank_account_id, currency_code) REFERENCES settlement.external_bank_account (id, currency_code)
);

CREATE TABLE bank_stub.simulated_bank_transfer_request (
    payment_provider_id uuid REFERENCES settlement.payment_provider,
    request_reference text,
    kind text NOT NULL CHECK (kind IN ('DEPOSIT', 'PAYOUT', 'RETURN')),
    fingerprint bytea NOT NULL,
    source_account_id uuid REFERENCES bank_stub.simulated_bank_account_balance,
    target_account_id uuid REFERENCES bank_stub.simulated_bank_account_balance,
    currency_code varchar(3) NOT NULL REFERENCES wallets.wallet_currency,
    amount_minor bigint NOT NULL CHECK (amount_minor > 0),
    outcome text NOT NULL CHECK (outcome IN ('PENDING', 'SUCCEEDED', 'FAILED')),
    outcome_code text,
    requested_at timestamptz NOT NULL DEFAULT now(),
    resolved_at timestamptz,
    PRIMARY KEY (payment_provider_id, request_reference)
);

CREATE TABLE audit.audit_event (
    id uuid PRIMARY KEY,
    actor_id uuid NOT NULL REFERENCES identity.security_principal,
    action text NOT NULL,
    entity_type text NOT NULL,
    entity_reference text NOT NULL,
    request_id text,
    reason_code text,
    changes jsonb NOT NULL DEFAULT '{}',
    occurred_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX audit_event_entity_idx ON audit.audit_event (entity_type, entity_reference, occurred_at DESC);

-- Server-side append-only protections and transactional ledger procedures

CREATE OR REPLACE FUNCTION ledger.reject_immutable_journal_mutation()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
    RAISE EXCEPTION 'table %.% is append-only and does not permit %', TG_TABLE_SCHEMA, TG_TABLE_NAME, TG_OP
        USING ERRCODE = '55000';
END;
$$;

CREATE TRIGGER journal_transaction_append_only_trg
    BEFORE UPDATE OR DELETE ON ledger.journal_transaction
    FOR EACH ROW EXECUTE FUNCTION ledger.reject_immutable_journal_mutation();

CREATE TRIGGER journal_transaction_no_truncate_trg
    BEFORE TRUNCATE ON ledger.journal_transaction
    FOR EACH STATEMENT EXECUTE FUNCTION ledger.reject_immutable_journal_mutation();

CREATE TRIGGER ledger_posting_append_only_trg
    BEFORE UPDATE OR DELETE ON ledger.ledger_posting
    FOR EACH ROW EXECUTE FUNCTION ledger.reject_immutable_journal_mutation();

CREATE TRIGGER ledger_posting_no_truncate_trg
    BEFORE TRUNCATE ON ledger.ledger_posting
    FOR EACH STATEMENT EXECUTE FUNCTION ledger.reject_immutable_journal_mutation();

CREATE OR REPLACE FUNCTION audit.reject_immutable_audit_mutation()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
    RAISE EXCEPTION 'table %.% is append-only and does not permit %', TG_TABLE_SCHEMA, TG_TABLE_NAME, TG_OP
        USING ERRCODE = '55000';
END;
$$;

CREATE TRIGGER audit_event_append_only_trg
    BEFORE UPDATE OR DELETE ON audit.audit_event
    FOR EACH ROW EXECUTE FUNCTION audit.reject_immutable_audit_mutation();

CREATE TRIGGER audit_event_no_truncate_trg
    BEFORE TRUNCATE ON audit.audit_event
    FOR EACH STATEMENT EXECUTE FUNCTION audit.reject_immutable_audit_mutation();

CREATE OR REPLACE FUNCTION operations.reject_immutable_transition_mutation()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
    RAISE EXCEPTION 'table %.% is append-only and does not permit %', TG_TABLE_SCHEMA, TG_TABLE_NAME, TG_OP
        USING ERRCODE = '55000';
END;
$$;

CREATE TRIGGER operation_state_transition_append_only_trg
    BEFORE UPDATE OR DELETE ON operations.operation_state_transition
    FOR EACH ROW EXECUTE FUNCTION operations.reject_immutable_transition_mutation();

CREATE TRIGGER operation_state_transition_no_truncate_trg
    BEFORE TRUNCATE ON operations.operation_state_transition
    FOR EACH STATEMENT EXECUTE FUNCTION operations.reject_immutable_transition_mutation();

CREATE OR REPLACE FUNCTION ledger.create_ledger_account(
    p_ledger_account_id uuid,
    p_currency_code varchar(3),
    p_wallet_id uuid,
    p_purpose text,
    p_system_shard smallint DEFAULT NULL
) RETURNS uuid
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = pg_catalog, ledger, pg_temp
AS $$
BEGIN
    INSERT INTO ledger.ledger_account (id, currency_code, wallet_id, purpose, system_shard)
    VALUES (p_ledger_account_id, p_currency_code, p_wallet_id, p_purpose, p_system_shard);

    INSERT INTO ledger.ledger_account_balance (ledger_account_id, purpose, balance_minor)
    VALUES (p_ledger_account_id, p_purpose, 0);

    RETURN p_ledger_account_id;
END;
$$;

CREATE OR REPLACE FUNCTION ledger.record_journal_transaction(
    p_journal_transaction_id uuid,
    p_monetary_operation_id uuid,
    p_stage text,
    p_ledger_account_ids uuid[],
    p_currency_codes varchar(3)[],
    p_posting_directions text[],
    p_posting_amounts_minor bigint[]
) RETURNS uuid
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = pg_catalog, ledger, pg_temp
AS $$
DECLARE
    v_count integer;
    v_idx integer;
    v_distinct_accounts uuid[];
    v_account_id uuid;
    v_delta bigint;
    v_unbalanced_currency text;
BEGIN
    IF p_journal_transaction_id IS NULL OR p_monetary_operation_id IS NULL OR p_stage IS NULL THEN
        RAISE EXCEPTION 'journal_transaction_id, monetary_operation_id, and stage must not be null'
            USING ERRCODE = '22004';
    END IF;

    IF p_ledger_account_ids IS NULL OR p_currency_codes IS NULL
        OR p_posting_directions IS NULL OR p_posting_amounts_minor IS NULL THEN
        RAISE EXCEPTION 'posting arrays must not be null'
            USING ERRCODE = '22004';
    END IF;

    IF array_ndims(p_ledger_account_ids) IS DISTINCT FROM 1
        OR array_ndims(p_currency_codes) IS DISTINCT FROM 1
        OR array_ndims(p_posting_directions) IS DISTINCT FROM 1
        OR array_ndims(p_posting_amounts_minor) IS DISTINCT FROM 1 THEN
        RAISE EXCEPTION 'posting arrays must be one-dimensional'
            USING ERRCODE = '22023';
    END IF;

    v_count := COALESCE(array_length(p_ledger_account_ids, 1), 0);
    IF v_count < 2
        OR v_count > 32767
        OR array_lower(p_ledger_account_ids, 1) <> 1
        OR array_lower(p_currency_codes, 1) <> 1
        OR array_lower(p_posting_directions, 1) <> 1
        OR array_lower(p_posting_amounts_minor, 1) <> 1
        OR array_length(p_currency_codes, 1) <> v_count
        OR array_length(p_posting_directions, 1) <> v_count
        OR array_length(p_posting_amounts_minor, 1) <> v_count THEN
        RAISE EXCEPTION 'posting arrays must be 1-based, equal length, and contain between 2 and 32767 entries'
            USING ERRCODE = '22023';
    END IF;

    FOR v_idx IN 1..v_count LOOP
        IF p_ledger_account_ids[v_idx] IS NULL
            OR p_currency_codes[v_idx] IS NULL
            OR p_posting_directions[v_idx] IS NULL
            OR p_posting_amounts_minor[v_idx] IS NULL THEN
            RAISE EXCEPTION 'posting line % contains null value', v_idx
                USING ERRCODE = '22004';
        END IF;
        IF p_posting_directions[v_idx] NOT IN ('DEBIT', 'CREDIT') THEN
            RAISE EXCEPTION 'invalid posting_direction at line %: %', v_idx, p_posting_directions[v_idx]
                USING ERRCODE = '22023';
        END IF;
        IF p_posting_amounts_minor[v_idx] <= 0 THEN
            RAISE EXCEPTION 'posting_amount_minor must be positive at line %', v_idx
                USING ERRCODE = '22023';
        END IF;
    END LOOP;

    SELECT currency_code
      INTO v_unbalanced_currency
      FROM unnest(p_currency_codes, p_posting_directions, p_posting_amounts_minor)
           AS entry(currency_code, direction, amount_minor)
     GROUP BY currency_code
    HAVING SUM(CASE WHEN direction = 'DEBIT' THEN amount_minor ELSE 0 END)
           <> SUM(CASE WHEN direction = 'CREDIT' THEN amount_minor ELSE 0 END)
        OR COUNT(*) FILTER (WHERE direction = 'DEBIT') = 0
        OR COUNT(*) FILTER (WHERE direction = 'CREDIT') = 0
     LIMIT 1;

    IF v_unbalanced_currency IS NOT NULL THEN
        RAISE EXCEPTION 'journal postings are unbalanced or missing debit/credit side for currency %', v_unbalanced_currency
            USING ERRCODE = '23514';
    END IF;

    -- Lock affected balance rows strictly one-by-one in ascending UUID order to prevent deadlocks
    SELECT ARRAY(
        SELECT DISTINCT account_id
          FROM unnest(p_ledger_account_ids) AS account_id
         ORDER BY account_id
    ) INTO v_distinct_accounts;

    FOREACH v_account_id IN ARRAY v_distinct_accounts LOOP
        PERFORM 1
           FROM ledger.ledger_account_balance bal
          WHERE bal.ledger_account_id = v_account_id
            FOR UPDATE;
        IF NOT FOUND THEN
            RAISE EXCEPTION 'ledger account % does not exist in ledger_account_balance', v_account_id
                USING ERRCODE = '23503';
        END IF;
    END LOOP;

    INSERT INTO ledger.journal_transaction (id, monetary_operation_id, stage)
    VALUES (p_journal_transaction_id, p_monetary_operation_id, p_stage);

    INSERT INTO ledger.ledger_posting (
        journal_transaction_id,
        line_no,
        ledger_account_id,
        currency_code,
        posting_direction,
        posting_amount_minor
    )
    SELECT p_journal_transaction_id,
           ordinality::smallint,
           account_id,
           currency_code,
           direction,
           amount_minor
      FROM unnest(
               p_ledger_account_ids,
               p_currency_codes,
               p_posting_directions,
               p_posting_amounts_minor
           ) WITH ORDINALITY AS entry(account_id, currency_code, direction, amount_minor);

    FOR v_account_id, v_delta IN
        SELECT account_id,
               SUM(CASE WHEN direction = 'CREDIT' THEN amount_minor ELSE -amount_minor END)::bigint AS net_delta
          FROM unnest(p_ledger_account_ids, p_posting_directions, p_posting_amounts_minor)
               AS entry(account_id, direction, amount_minor)
         GROUP BY account_id
         ORDER BY account_id
    LOOP
        UPDATE ledger.ledger_account_balance
           SET balance_minor = balance_minor + v_delta
         WHERE ledger_account_id = v_account_id;
    END LOOP;

    RETURN p_journal_transaction_id;
END;
$$;

-- Database role separation

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'vibewallet_app') THEN
        CREATE ROLE vibewallet_app NOLOGIN;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'vibewallet_readonly') THEN
        CREATE ROLE vibewallet_readonly NOLOGIN;
    END IF;
END
$$;

REVOKE ALL ON SCHEMA identity, owners, kyc, wallets, ledger, pricing, operations, settlement, bank_stub, audit FROM PUBLIC;
REVOKE ALL ON ALL TABLES IN SCHEMA identity, owners, kyc, wallets, ledger, pricing, operations, settlement, bank_stub, audit FROM PUBLIC;
REVOKE ALL ON ALL FUNCTIONS IN SCHEMA ledger, audit, operations FROM PUBLIC;

GRANT USAGE ON SCHEMA identity, owners, kyc, wallets, ledger, pricing, operations, settlement, bank_stub, audit
    TO vibewallet_app, vibewallet_readonly;

GRANT SELECT ON ALL TABLES IN SCHEMA identity, owners, kyc, wallets, ledger, pricing, operations, settlement, bank_stub, audit
    TO vibewallet_readonly;

-- Static reference catalogs are read-only for the application runtime role.
GRANT SELECT ON
    identity.security_role,
    settlement.supported_country
    TO vibewallet_app;

-- Append-only and historical tables do not grant UPDATE or DELETE.
GRANT SELECT, INSERT ON
    kyc.kyc_check_result,
    kyc.kyc_decision,
    wallets.wallet,
    pricing.operation_fee_rate,
    pricing.bank_payout_review_policy,
    pricing.operation_quote,
    settlement.payout_route_version,
    settlement.payout_route_destination_bank,
    settlement.payout_dispatch_run,
    operations.operation_idempotency_key,
    operations.operation_state_transition,
    operations.operation_investigation_note,
    audit.audit_event
    TO vibewallet_app;

-- Mutable operational tables prohibit hard DELETE to preserve audit and financial history.
GRANT SELECT, INSERT, UPDATE ON
    identity.security_principal,
    identity.login_credential,
    identity.login_session,
    owners.wallet_owner_type,
    owners.wallet_owner,
    owners.wallet_owner_freeze,
    kyc.kyc_application,
    kyc.kyc_capture_session,
    kyc.simulated_registry_person,
    kyc.simulated_registry_identity_document,
    wallets.wallet_currency,
    settlement.external_bank,
    settlement.external_bank_account,
    settlement.settlement_counterparty,
    settlement.payment_provider,
    settlement.payout_route,
    settlement.payout_route_schedule,
    settlement.bank_deposit,
    settlement.bank_payout,
    settlement.payout_batch,
    settlement.payout_batch_item,
    settlement.bank_return_request,
    settlement.payment_provider_event,
    operations.monetary_operation,
    operations.wallet_funds_reservation,
    operations.payout_suspension,
    operations.operation_investigation,
    operations.workflow_task,
    bank_stub.simulated_bank_account_balance,
    bank_stub.simulated_bank_transfer_request
    TO vibewallet_app;

-- Junction and draft-replacement tables allow removing or replacing rows.
GRANT SELECT, INSERT, DELETE ON
    identity.principal_role_grant,
    kyc.simulated_watchlist_entry
    TO vibewallet_app;

GRANT SELECT, INSERT, UPDATE, DELETE ON
    kyc.kyc_capture_artifact
    TO vibewallet_app;

-- Ledger tables are strictly read-only for the application role; writes go solely through stored procedures.
GRANT SELECT ON
    ledger.ledger_account,
    ledger.ledger_account_balance,
    ledger.journal_transaction,
    ledger.ledger_posting
    TO vibewallet_app;

GRANT EXECUTE ON FUNCTION ledger.create_ledger_account(uuid, varchar, uuid, text, smallint) TO vibewallet_app;
GRANT EXECUTE ON FUNCTION ledger.record_journal_transaction(uuid, uuid, text, uuid[], varchar[], text[], bigint[]) TO vibewallet_app;

-- Reference seed data

INSERT INTO wallets.wallet_currency (code, name, minor_unit_scale, enabled) VALUES
    ('USD', 'US Dollar', 2, true),
    ('EUR', 'Euro', 2, true),
    ('RUB', 'Russian Ruble', 2, true),
    ('BYN', 'Belarusian Ruble', 2, true),
    ('GBP', 'Pound Sterling', 2, true),
    ('CHF', 'Swiss Franc', 2, true),
    ('CNY', 'Chinese Yuan', 2, true),
    ('KZT', 'Kazakhstani Tenge', 2, true),
    ('JPY', 'Japanese Yen', 0, true),
    ('KWD', 'Kuwaiti Dinar', 3, true);

INSERT INTO settlement.supported_country (code, name, default_currency_code, enabled) VALUES
    ('RU', 'Russia', 'RUB', true);

INSERT INTO owners.wallet_owner_type (id, code, label, personal_registration_enabled, enabled) VALUES
    ('00000000-0000-0000-0000-000000000101', 'INDIVIDUAL', 'Individual', true, true);

INSERT INTO identity.security_role (code, label, description) VALUES
    ('OWNER', 'Wallet Owner', 'Individual owner using the client cabinet and wallets'),
    ('KYC_OPERATOR', 'KYC Operator', 'Reviews disputed KYC applications and verification checks'),
    ('PAYMENT_OPERATOR', 'Payment Operator', 'Handles manual payout reviews, dispatches, freezes, and investigations'),
    ('ADMIN', 'Administrator', 'Configures owner types, fee rates, policies, banks, providers, counterparties, and routes'),
    ('INTEGRATION', 'Licensee Integration', 'Licensee backend integration client operating on behalf of owners'),
    ('DEMO_OPERATOR', 'Demo Operator', 'Controls simulated provider and registry outcomes in demo environments');

INSERT INTO identity.security_principal (id, kind, external_subject, enabled) VALUES
    ('00000000-0000-0000-0000-000000000001', 'SYSTEM', 'system:core', true);
