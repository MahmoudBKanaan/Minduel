-- Privacy administration needs governed legal-hold CRUD while the runtime role
-- remains unable to address the restricted base relations directly.
CREATE OR REPLACE VIEW minduel.admin_legal_hold
WITH (security_barrier = true)
AS SELECT * FROM minduel.legal_hold;

CREATE OR REPLACE VIEW minduel.admin_legal_hold_audit
WITH (security_barrier = true)
AS SELECT * FROM minduel.legal_hold_audit;

REVOKE ALL ON minduel.admin_legal_hold FROM PUBLIC;
REVOKE ALL ON minduel.admin_legal_hold_audit FROM PUBLIC;

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'minduel_app') THEN
        GRANT SELECT, INSERT, UPDATE ON minduel.admin_legal_hold TO minduel_app;
        GRANT SELECT, INSERT ON minduel.admin_legal_hold_audit TO minduel_app;
    END IF;
END
$$;
