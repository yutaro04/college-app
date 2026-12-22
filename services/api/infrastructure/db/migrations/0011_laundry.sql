-- ランドリー（4 階。男女別）の使用状況。寮生が自分で「開始」「取り出した」を押す自己申告式
-- 旧 Web 版（collegeCalendar/frontend の Laundry。Supabase の laundry テーブル）と同じ機械の id を使う
-- 「完了」は保存しない: status = 'active' かつ finished_at が過去なら、API が 'finished' として返す
-- finished_at / updated_at は ISO 8601（UTC, ミリ秒付き）

PRAGMA foreign_keys = ON;

CREATE TABLE laundry_machines (
  id TEXT PRIMARY KEY,                       -- 'men-washer-s1' など
  room TEXT NOT NULL CHECK (room IN ('men', 'women')),
  kind TEXT NOT NULL CHECK (kind IN ('washer_s', 'washer_a', 'dryer')),
  number INTEGER NOT NULL,                   -- 種類ごとの番号（S1〜S9・A1〜A4・乾燥機 1〜4）
  sort_order INTEGER NOT NULL,
  status TEXT NOT NULL DEFAULT 'available' CHECK (status IN ('available', 'active', 'error', 'out_of_order')),
  finished_at TEXT,                          -- active のときだけ。終了予定時刻
  comment TEXT,
  -- 開始した人。通知を本人にだけ出すため、API は「自分か」だけを返し、誰かは返さない
  started_by TEXT REFERENCES residents(id) ON DELETE SET NULL,
  updated_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ', 'now'))
);

-- 洗濯機 S が 9 台・A が 4 台・乾燥機が 4 台ずつ（洗濯機は男女別 13 台）
INSERT INTO laundry_machines (id, room, kind, number, sort_order) VALUES
  ('men-washer-s1', 'men', 'washer_s', 1, 1),
  ('men-washer-s2', 'men', 'washer_s', 2, 2),
  ('men-washer-s3', 'men', 'washer_s', 3, 3),
  ('men-washer-s4', 'men', 'washer_s', 4, 4),
  ('men-washer-s5', 'men', 'washer_s', 5, 5),
  ('men-washer-s6', 'men', 'washer_s', 6, 6),
  ('men-washer-s7', 'men', 'washer_s', 7, 7),
  ('men-washer-s8', 'men', 'washer_s', 8, 8),
  ('men-washer-s9', 'men', 'washer_s', 9, 9),
  ('men-washer-a1', 'men', 'washer_a', 1, 10),
  ('men-washer-a2', 'men', 'washer_a', 2, 11),
  ('men-washer-a3', 'men', 'washer_a', 3, 12),
  ('men-washer-a4', 'men', 'washer_a', 4, 13),
  ('men-dryer-1', 'men', 'dryer', 1, 14),
  ('men-dryer-2', 'men', 'dryer', 2, 15),
  ('men-dryer-3', 'men', 'dryer', 3, 16),
  ('men-dryer-4', 'men', 'dryer', 4, 17),
  ('women-washer-s1', 'women', 'washer_s', 1, 1),
  ('women-washer-s2', 'women', 'washer_s', 2, 2),
  ('women-washer-s3', 'women', 'washer_s', 3, 3),
  ('women-washer-s4', 'women', 'washer_s', 4, 4),
  ('women-washer-s5', 'women', 'washer_s', 5, 5),
  ('women-washer-s6', 'women', 'washer_s', 6, 6),
  ('women-washer-s7', 'women', 'washer_s', 7, 7),
  ('women-washer-s8', 'women', 'washer_s', 8, 8),
  ('women-washer-s9', 'women', 'washer_s', 9, 9),
  ('women-washer-a1', 'women', 'washer_a', 1, 10),
  ('women-washer-a2', 'women', 'washer_a', 2, 11),
  ('women-washer-a3', 'women', 'washer_a', 3, 12),
  ('women-washer-a4', 'women', 'washer_a', 4, 13),
  ('women-dryer-1', 'women', 'dryer', 1, 14),
  ('women-dryer-2', 'women', 'dryer', 2, 15),
  ('women-dryer-3', 'women', 'dryer', 3, 16),
  ('women-dryer-4', 'women', 'dryer', 4, 17);
