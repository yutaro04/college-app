-- COLLEGE APP API — 日記の「日常」をみんなで見られるようにする
--
-- これまで: 1 人 1 日 1 本（UNIQUE (resident_id, clip_date)）・本人だけが見る
-- これから: 1 人 1 日 3 本まで（上限はアプリ側ではなく API の INSERT で守る）・みんなが見る・自分の分は消せる
-- SQLite は制約を外せないので、作り直して移す。動画は横長で撮るようになったが、移した分は縦長のまま
CREATE TABLE daily_clips_new (
  id TEXT PRIMARY KEY,
  resident_id TEXT NOT NULL REFERENCES residents(id) ON DELETE CASCADE,
  clip_date TEXT NOT NULL,
  r2_key TEXT NOT NULL,
  -- 一覧用の小さな JPEG。移した分には無い（アプリが動画から作る）
  thumbnail_r2_key TEXT,
  duration_ms INTEGER,
  caption TEXT,
  created_at TEXT NOT NULL
);
INSERT INTO daily_clips_new (id, resident_id, clip_date, r2_key, duration_ms, caption, created_at)
  SELECT id, resident_id, clip_date, r2_key, duration_ms, caption, updated_at FROM daily_clips;
DROP TABLE daily_clips;
ALTER TABLE daily_clips_new RENAME TO daily_clips;
CREATE INDEX idx_daily_clips_date ON daily_clips(clip_date, created_at);
CREATE INDEX idx_daily_clips_resident ON daily_clips(resident_id, clip_date);

-- 日ごとの本数（カレンダーの月表示用）。daily_clips を数えると月に何千行も読むので、増減をトリガーで持っておく
CREATE TABLE daily_clip_days (
  clip_date TEXT PRIMARY KEY,
  clip_count INTEGER NOT NULL
);
INSERT INTO daily_clip_days (clip_date, clip_count) SELECT clip_date, COUNT(*) FROM daily_clips GROUP BY clip_date;

CREATE TRIGGER daily_clips_count_insert AFTER INSERT ON daily_clips BEGIN
  INSERT INTO daily_clip_days (clip_date, clip_count) VALUES (NEW.clip_date, 1)
    ON CONFLICT (clip_date) DO UPDATE SET clip_count = clip_count + 1;
END;

CREATE TRIGGER daily_clips_count_delete AFTER DELETE ON daily_clips BEGIN
  UPDATE daily_clip_days SET clip_count = clip_count - 1 WHERE clip_date = OLD.clip_date;
END;

-- イベントはカレンダーと結び付けず、居住者がその都度作る。一覧を日付で引くための索引
CREATE INDEX idx_events_event_date ON events(event_date);
