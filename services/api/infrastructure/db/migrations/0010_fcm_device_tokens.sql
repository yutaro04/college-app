-- COLLEGE APP API — Android（FCM）のプッシュ通知の宛先
--
-- device_tokens.environment に 'fcm'（Firebase Cloud Messaging の登録トークン）を足す。
-- SQLite は CHECK 制約を変えられないので、テーブルを作り直して中身を移す
CREATE TABLE device_tokens_new (
  token TEXT PRIMARY KEY,
  resident_id TEXT NOT NULL REFERENCES residents(id) ON DELETE CASCADE,
  environment TEXT NOT NULL CHECK (environment IN ('sandbox', 'production', 'fcm')),
  updated_at TEXT NOT NULL
);
INSERT INTO device_tokens_new (token, resident_id, environment, updated_at)
  SELECT token, resident_id, environment, updated_at FROM device_tokens;
DROP TABLE device_tokens;
ALTER TABLE device_tokens_new RENAME TO device_tokens;
CREATE INDEX idx_device_tokens_resident ON device_tokens(resident_id);
