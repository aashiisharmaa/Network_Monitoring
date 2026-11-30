-- Apply to an existing upload_jobs table after backing it up. Historical jobs
-- are deliberately left without ownership: uploadedBy is client supplied and
-- cannot safely be used to infer an actor or company.
SET @owner_user_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'upload_jobs' AND COLUMN_NAME = 'ownerUserId'
);
SET @owner_user_ddl = IF(@owner_user_column_exists = 0,
    'ALTER TABLE upload_jobs ADD COLUMN ownerUserId BIGINT NULL', 'SELECT 1');
PREPARE owner_user_statement FROM @owner_user_ddl;
EXECUTE owner_user_statement;
DEALLOCATE PREPARE owner_user_statement;

SET @owner_company_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'upload_jobs' AND COLUMN_NAME = 'ownerCompanyId'
);
SET @owner_company_ddl = IF(@owner_company_column_exists = 0,
    'ALTER TABLE upload_jobs ADD COLUMN ownerCompanyId BIGINT NULL', 'SELECT 1');
PREPARE owner_company_statement FROM @owner_company_ddl;
EXECUTE owner_company_statement;
DEALLOCATE PREPARE owner_company_statement;
