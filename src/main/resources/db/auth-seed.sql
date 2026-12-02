-- =====================================================================
-- Credentials for POST /login (BCrypt, $2a$ cost 10)
-- Backfills password_hash for the demo users created by seed-workflow.sql.
-- Plaintext (DEMO ONLY - replace before production):
--
--   U-D-SHARMA   Demo@222     (dealer:  D-DLR-SHARMA)
--   U-D-KHANNA   Demo@333     (dealer:  D-DLR-KHANNA)
--   U-D-PUNE     Demo@444     (dealer:  D-DLR-PUNE)
--   U-C-CSMN     Demo@555     (cluster: D-CSM-N, no dealer claim)
--   U-ADM        Demo@111     (admin,   no dealer claim)
--
-- Idempotent: runs every startup; `AND password_hash IS NULL` backfills only
-- rows that never received a hash and never overwrites a password changed later.
-- =====================================================================

UPDATE snop.app_user SET password_hash = '$2a$10$V9amqL7hb/URjdHFn/ynpOd0hZKwpw..HLMVZX3xTD2rRWFbYUYRS' WHERE user_id = 'U-D-SHARMA' AND password_hash IS NULL;
UPDATE snop.app_user SET password_hash = '$2a$10$qidKtPGVGx98Pwf39.fz3uD.WDz0dDJmFYHfxosGyS9ryxI6iQ9x2' WHERE user_id = 'U-D-KHANNA' AND password_hash IS NULL;
UPDATE snop.app_user SET password_hash = '$2a$10$okvtufa67wPZahudlLxFCOgvL3CO1yTj0QThoeQt9cuTR7J1jI98m' WHERE user_id = 'U-D-PUNE'   AND password_hash IS NULL;
UPDATE snop.app_user SET password_hash = '$2a$10$38NO1NBFmwaxJJm3dOU.5OhWxud/W6PlqPOraY8CeBALy.gAJpguy' WHERE user_id = 'U-C-CSMN'   AND password_hash IS NULL;
UPDATE snop.app_user SET password_hash = '$2a$10$ZADk7hZy/KFxWBi4W8coSeFEzn84Ni1./zXzlLiho.satLZpkahq.' WHERE user_id = 'U-ADM'      AND password_hash IS NULL;
