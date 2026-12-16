-- Makes CONTENT_HASH unique, as the Asset entity already declares. Without it two concurrent uploads
-- of the same file could both insert a row, after which findByContentHash matches two rows and every
-- later upload of that content fails.

-- Existing duplicates cannot simply be deleted: posts reference assets by FILE_NAME, so removing a
-- row would make that post's image return 404. Instead the oldest row per hash stays the canonical
-- one (used for deduplication), and every later duplicate gets a distinct, marked hash. Those rows
-- keep serving their files by name, but are never matched for deduplication again.
UPDATE CDN.ASSET A
SET CONTENT_HASH = A.CONTENT_HASH || '-duplicate-' || A.ID
FROM (
    SELECT ID,
           ROW_NUMBER() OVER (PARTITION BY CONTENT_HASH ORDER BY UPLOAD_TIME, ID) AS RN
    FROM CDN.ASSET
) D
WHERE A.ID = D.ID
  AND D.RN > 1;

ALTER TABLE CDN.ASSET ADD CONSTRAINT CONTENT_HASH_UNIQUE UNIQUE (CONTENT_HASH);

-- The unique constraint is backed by its own index, so the plain one is redundant.
DROP INDEX CDN.CONTENT_HASH_INDEX;
