-- Remediation searches with the purpose the agent's token had when it answered.
ALTER TABLE answer_content ADD COLUMN purpose VARCHAR(128);
