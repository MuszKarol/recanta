-- Lookups by agent from trace-query-service; the expression matches CallerContext.agentId().
CREATE INDEX knowledge_usage_agent_idx ON knowledge_usage (tenant_id, COALESCE(actor_id, client_id, subject_id), occurred_at);
