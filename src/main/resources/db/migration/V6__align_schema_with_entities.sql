-- The app previously used Hibernate ddl-auto=update, so some databases already
-- contain some or all of these columns. Make this migration safe for both those
-- databases and databases created only from the earlier Flyway migrations.
DROP PROCEDURE IF EXISTS align_schema_with_entities_v6;
DELIMITER $$
CREATE PROCEDURE align_schema_with_entities_v6()
BEGIN
    DECLARE item_count INT DEFAULT 0;

    ALTER TABLE `user`
        MODIFY COLUMN user_name VARCHAR(255) NOT NULL,
        MODIFY COLUMN password VARCHAR(255) NOT NULL,
        MODIFY COLUMN email VARCHAR(255) NOT NULL;

    SELECT COUNT(*) INTO item_count FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'user' AND COLUMN_NAME = 'role';
    IF item_count = 0 THEN
        ALTER TABLE `user` ADD COLUMN role VARCHAR(30) NOT NULL DEFAULT 'USER';
    ELSE
        ALTER TABLE `user` MODIFY COLUMN role VARCHAR(30) NOT NULL DEFAULT 'USER';
    END IF;

    SELECT COUNT(*) INTO item_count FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'games' AND COLUMN_NAME = 'white_time_remaining';
    IF item_count = 0 THEN
        ALTER TABLE games ADD COLUMN white_time_remaining BIGINT NOT NULL DEFAULT 300;
    ELSE
        UPDATE games SET white_time_remaining = 300 WHERE white_time_remaining IS NULL;
        ALTER TABLE games MODIFY COLUMN white_time_remaining BIGINT NOT NULL DEFAULT 300;
    END IF;

    SELECT COUNT(*) INTO item_count FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'games' AND COLUMN_NAME = 'black_time_remaining';
    IF item_count = 0 THEN
        ALTER TABLE games ADD COLUMN black_time_remaining BIGINT NOT NULL DEFAULT 300;
    ELSE
        UPDATE games SET black_time_remaining = 300 WHERE black_time_remaining IS NULL;
        ALTER TABLE games MODIFY COLUMN black_time_remaining BIGINT NOT NULL DEFAULT 300;
    END IF;

    SELECT COUNT(*) INTO item_count FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'games' AND COLUMN_NAME = 'last_move_at';
    IF item_count = 0 THEN
        ALTER TABLE games ADD COLUMN last_move_at DATETIME NULL;
    END IF;

    SELECT COUNT(*) INTO item_count FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'moves' AND COLUMN_NAME = 'san';
    IF item_count = 0 THEN
        ALTER TABLE moves ADD COLUMN san VARCHAR(255) NULL;
    END IF;

    SELECT COUNT(*) INTO item_count FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'payment_transactions' AND COLUMN_NAME = 'payment_method';
    IF item_count = 0 THEN
        ALTER TABLE payment_transactions ADD COLUMN payment_method VARCHAR(20) NOT NULL DEFAULT 'CHAPA';
    END IF;
    SELECT COUNT(*) INTO item_count FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'payment_transactions' AND COLUMN_NAME = 'receipt_reference';
    IF item_count = 0 THEN
        ALTER TABLE payment_transactions ADD COLUMN receipt_reference VARCHAR(150) NULL;
    END IF;
    SELECT COUNT(*) INTO item_count FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'payment_transactions' AND COLUMN_NAME = 'receipt_provider';
    IF item_count = 0 THEN
        ALTER TABLE payment_transactions ADD COLUMN receipt_provider VARCHAR(30) NULL;
    END IF;

    ALTER TABLE manual_deposits MODIFY COLUMN status VARCHAR(30) NOT NULL DEFAULT 'PENDING';
    SELECT COUNT(*) INTO item_count FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'manual_deposits' AND COLUMN_NAME = 'payment_provider';
    IF item_count = 0 THEN
        ALTER TABLE manual_deposits ADD COLUMN payment_provider VARCHAR(30) NULL;
    END IF;
    SELECT COUNT(*) INTO item_count FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'manual_deposits' AND COLUMN_NAME = 'external_reference';
    IF item_count = 0 THEN
        ALTER TABLE manual_deposits ADD COLUMN external_reference VARCHAR(150) NULL;
    END IF;
    SELECT COUNT(*) INTO item_count FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'manual_deposits' AND COLUMN_NAME = 'verification_status';
    IF item_count = 0 THEN
        ALTER TABLE manual_deposits ADD COLUMN verification_status VARCHAR(30) NOT NULL DEFAULT 'NOT_CHECKED';
    END IF;
    SELECT COUNT(*) INTO item_count FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'manual_deposits' AND COLUMN_NAME = 'verification_message';
    IF item_count = 0 THEN
        ALTER TABLE manual_deposits ADD COLUMN verification_message VARCHAR(500) NULL;
    END IF;
    SELECT COUNT(*) INTO item_count FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'manual_deposits' AND COLUMN_NAME = 'verified_at';
    IF item_count = 0 THEN
        ALTER TABLE manual_deposits ADD COLUMN verified_at DATETIME NULL;
    END IF;

    ALTER TABLE match_escrow MODIFY COLUMN status VARCHAR(20) NOT NULL DEFAULT 'LOCKED';

    SELECT COUNT(*) INTO item_count FROM information_schema.STATISTICS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'user' AND INDEX_NAME = 'uk_user_name';
    IF item_count = 0 THEN
        ALTER TABLE `user` ADD CONSTRAINT uk_user_name UNIQUE (user_name);
    END IF;
    SELECT COUNT(*) INTO item_count FROM information_schema.STATISTICS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'user' AND INDEX_NAME = 'uk_user_email';
    IF item_count = 0 THEN
        ALTER TABLE `user` ADD CONSTRAINT uk_user_email UNIQUE (email);
    END IF;
    SELECT COUNT(*) INTO item_count FROM information_schema.STATISTICS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'manual_deposits'
          AND INDEX_NAME = 'uk_manual_deposit_provider_reference';
    IF item_count = 0 THEN
        CREATE UNIQUE INDEX uk_manual_deposit_provider_reference
            ON manual_deposits (payment_provider, external_reference);
    END IF;
END$$
CALL align_schema_with_entities_v6()$$
DROP PROCEDURE align_schema_with_entities_v6$$
DELIMITER ;
