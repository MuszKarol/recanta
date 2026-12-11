-- Second line of tenant isolation (ADR 0031): every table with a tenant_id column only shows and accepts rows of
-- the tenant in recanta.tenant_id; an empty or missing setting means work across tenants. FORCE makes the policy
-- apply to the owner too, which is the role services connect with. Superusers and BYPASSRLS roles skip it.
-- Runs after every migrate, so tables added later are covered; tables already covered are not touched.
DO $$
DECLARE
    target regclass;
    visible CONSTANT text := 'tenant_id = coalesce(nullif(current_setting(''recanta.tenant_id'', true), ''''), tenant_id)';
BEGIN
    FOR target IN
        SELECT c.oid::regclass
        FROM pg_class c
        JOIN pg_attribute a ON a.attrelid = c.oid AND a.attname = 'tenant_id' AND NOT a.attisdropped
        WHERE c.relnamespace = current_schema()::regnamespace
          AND c.relkind IN ('r', 'p')
          AND NOT (c.relrowsecurity AND c.relforcerowsecurity
                   AND EXISTS (SELECT 1 FROM pg_policy p WHERE p.polrelid = c.oid AND p.polname = 'tenant_isolation'))
    LOOP
        EXECUTE format('ALTER TABLE %s ENABLE ROW LEVEL SECURITY', target);
        EXECUTE format('ALTER TABLE %s FORCE ROW LEVEL SECURITY', target);
        IF NOT EXISTS (SELECT 1 FROM pg_policy p WHERE p.polrelid = target AND p.polname = 'tenant_isolation') THEN
            EXECUTE format('CREATE POLICY tenant_isolation ON %s USING (%s) WITH CHECK (%s)', target, visible, visible);
        END IF;
    END LOOP;
END
$$;
