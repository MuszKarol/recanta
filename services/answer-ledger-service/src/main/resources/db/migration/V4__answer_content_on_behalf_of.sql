-- The user an agent acted for through token exchange; NULL when the agent acted on its own.
ALTER TABLE answer_content ADD COLUMN on_behalf_of VARCHAR(128);
