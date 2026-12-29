-- Users are identified by (issuer, subject). The gateway accepts tokens from several identity
-- providers, and a token's subject (sub) is only unique within its issuer: two providers may give
-- different people the same subject.

ALTER TABLE USER_MANAGEMENT.USER_PROFILE ADD COLUMN ISSUER VARCHAR(512);

-- Profiles created before this migration came from unverified tokens, so their issuer is unknown.
-- They keep their data but can't be matched to a token until their ISSUER is set to the real one
-- (e.g. UPDATE ... SET ISSUER = 'https://accounts.google.com' WHERE ...).
UPDATE USER_MANAGEMENT.USER_PROFILE SET ISSUER = 'urn:momento:unknown-issuer' WHERE ISSUER IS NULL;

ALTER TABLE USER_MANAGEMENT.USER_PROFILE ALTER COLUMN ISSUER SET NOT NULL;

-- Replace the subject-only uniqueness (Postgres' generated name for the inline UNIQUE of V1) and its
-- index with uniqueness of the pair, whose index also serves lookups by (issuer, subject).
ALTER TABLE USER_MANAGEMENT.USER_PROFILE DROP CONSTRAINT user_profile_authentication_provider_id_key;
DROP INDEX USER_MANAGEMENT.AUTHENTICATION_PROVIDER_ID_INDEX;

ALTER TABLE USER_MANAGEMENT.USER_PROFILE
    ADD CONSTRAINT ISSUER_AUTHENTICATION_PROVIDER_ID_UNIQUE UNIQUE (ISSUER, AUTHENTICATION_PROVIDER_ID);
