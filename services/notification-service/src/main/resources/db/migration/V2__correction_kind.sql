ALTER TABLE notification_dispatch DROP CONSTRAINT IF EXISTS notification_dispatch_kind_check;
ALTER TABLE notification_dispatch ADD CONSTRAINT notification_dispatch_kind_check
    CHECK (kind IN ('INITIAL', 'REMINDER', 'CORRECTION'));
