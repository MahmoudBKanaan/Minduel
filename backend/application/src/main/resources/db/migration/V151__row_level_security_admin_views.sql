-- Restricted operational views so support, moderation, privacy and analytics roles
-- never need SELECT on raw cross-domain tables. Views project minimised columns only.

CREATE SCHEMA IF NOT EXISTS minduel_ops;

REVOKE ALL ON SCHEMA minduel_ops FROM PUBLIC;
GRANT USAGE ON SCHEMA minduel_ops TO minduel_app, minduel_readonly,
    minduel_moderation, minduel_privacy_job, minduel_analytics;

-- Support: account status and public profile only (no vectors, notes, tokens).
CREATE OR REPLACE VIEW minduel_ops.support_account_overview AS
SELECT a.id AS account_id,
       a.status,
       a.created_at,
       a.updated_at,
       p.alias,
       p.language,
       p.avatar_id
  FROM minduel.account a
  LEFT JOIN minduel.participant_profile p ON p.account_id = a.id;

COMMENT ON VIEW minduel_ops.support_account_overview IS
    'Support projection: account status and public profile fields only.';

-- Moderation: reports and cases without ciphertext note bodies.
CREATE OR REPLACE VIEW minduel_ops.moderation_queue AS
SELECT r.id AS report_id,
       r.reporter_account_id,
       r.target_account_id,
       r.reason_code,
       r.severity,
       r.status AS report_status,
       r.created_at AS report_created_at,
       c.id AS case_id,
       c.state AS case_state,
       c.priority,
       c.assigned_to,
       c.due_at
  FROM minduel.report r
  LEFT JOIN minduel.moderation_case c ON c.primary_report_id = r.id;

COMMENT ON VIEW minduel_ops.moderation_queue IS
    'Moderation projection: report/case workflow without encrypted note ciphertext.';

CREATE OR REPLACE VIEW minduel_ops.moderation_action_history AS
SELECT id,
       case_id,
       target_account_id,
       action_type,
       reason_code,
       starts_at,
       ends_at,
       actor_id,
       created_at
  FROM minduel.moderation_action;

COMMENT ON VIEW minduel_ops.moderation_action_history IS
    'Moderation projection: immutable action history without private identity attributes.';

-- Privacy: request status and processor completion without export object bodies.
CREATE OR REPLACE VIEW minduel_ops.privacy_request_status AS
SELECT pr.id AS request_id,
       pr.account_id,
       pr.type,
       pr.status,
       pr.requested_at,
       pr.due_at,
       pr.completed_at,
       pr.expires_at,
       pr.version,
       (pr.export_object_key IS NOT NULL) AS export_object_present
  FROM minduel.privacy_request pr;

COMMENT ON VIEW minduel_ops.privacy_request_status IS
    'Privacy ops projection: request status without export payload content.';

CREATE OR REPLACE VIEW minduel_ops.privacy_processor_status AS
SELECT id,
       privacy_request_id,
       processor_key,
       operation,
       status,
       requested_at,
       completed_at,
       (evidence_ref IS NOT NULL) AS evidence_present
  FROM minduel.processor_operation;

COMMENT ON VIEW minduel_ops.privacy_processor_status IS
    'Privacy ops projection: processor operation status without evidence blobs.';

-- Analytics: aggregate-friendly event rows already redacted; still view-scoped.
CREATE OR REPLACE VIEW minduel_ops.analytics_event_minimised AS
SELECT id,
       account_pseudonym,
       event_name,
       schema_version,
       consent_class,
       occurred_at
  FROM minduel.analytics_event;

COMMENT ON VIEW minduel_ops.analytics_event_minimised IS
    'Analytics projection: event metadata without payload_json.';

-- Grants: narrow role access to views, not base tables.
GRANT SELECT ON minduel_ops.support_account_overview TO minduel_app, minduel_readonly;
GRANT SELECT ON minduel_ops.moderation_queue TO minduel_moderation, minduel_app;
GRANT SELECT ON minduel_ops.moderation_action_history TO minduel_moderation, minduel_app;
GRANT SELECT ON minduel_ops.privacy_request_status TO minduel_privacy_job, minduel_app;
GRANT SELECT ON minduel_ops.privacy_processor_status TO minduel_privacy_job, minduel_app;
GRANT SELECT ON minduel_ops.analytics_event_minimised TO minduel_analytics, minduel_readonly;

-- Explicitly avoid granting raw cross-domain tables to specialised roles here.
-- minduel_app retains baseline grants from roles.sql; specialised roles use views.
REVOKE ALL ON TABLE minduel.assessment_response FROM minduel_moderation, minduel_analytics, minduel_privacy_job;
REVOKE ALL ON TABLE minduel.affinity_vector FROM minduel_moderation, minduel_analytics, minduel_privacy_job;
REVOKE ALL ON TABLE minduel.report FROM minduel_analytics, minduel_privacy_job;
REVOKE ALL ON TABLE minduel.appeal FROM minduel_analytics;
REVOKE ALL ON TABLE minduel.push_token FROM minduel_moderation, minduel_analytics, minduel_privacy_job;
REVOKE ALL ON TABLE minduel.deletion_tombstone FROM minduel_app, minduel_moderation, minduel_analytics;
REVOKE ALL ON TABLE minduel.legal_hold FROM minduel_app, minduel_moderation, minduel_analytics;
REVOKE ALL ON TABLE minduel.legal_hold_audit FROM minduel_app, minduel_moderation, minduel_analytics;
REVOKE ALL ON TABLE minduel.audit_event FROM minduel_app, minduel_moderation, minduel_analytics, minduel_privacy_job;
