-- COLLEGE APP API — プッシュ通知（APNs）の宛先
--
-- アプリが起動時に APNs から受け取ったデバイストークンを登録する。1 人が複数の端末を持てる。
-- environment は APNs の送り先（Xcode から入れた開発版は sandbox、TestFlight / App Store 版は production）。
-- APNs が「もう使えない」と返したトークンは送信時に消す
CREATE TABLE device_tokens (
  token TEXT PRIMARY KEY,
  resident_id TEXT NOT NULL REFERENCES residents(id) ON DELETE CASCADE,
  environment TEXT NOT NULL CHECK (environment IN ('sandbox', 'production')),
  updated_at TEXT NOT NULL
);
CREATE INDEX idx_device_tokens_resident ON device_tokens(resident_id);
