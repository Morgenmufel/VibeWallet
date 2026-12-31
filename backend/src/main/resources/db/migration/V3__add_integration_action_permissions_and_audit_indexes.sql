CREATE TABLE identity.integration_action_permission (
    principal_id uuid NOT NULL REFERENCES identity.security_principal (id),
    wallet_owner_id uuid NOT NULL,
    action text NOT NULL CHECK (length(action) > 0),
    granted_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (principal_id, wallet_owner_id, action)
);
CREATE INDEX integration_action_permission_lookup_idx
    ON identity.integration_action_permission (wallet_owner_id, action, principal_id);

GRANT SELECT, INSERT, DELETE ON identity.integration_action_permission TO vibewallet_app;
GRANT SELECT ON identity.integration_action_permission TO vibewallet_readonly;

CREATE INDEX audit_event_occurred_at_idx ON audit.audit_event (occurred_at DESC, id DESC);
CREATE INDEX audit_event_actor_idx ON audit.audit_event (actor_id, occurred_at DESC);
CREATE INDEX audit_event_action_idx ON audit.audit_event (action, occurred_at DESC);
