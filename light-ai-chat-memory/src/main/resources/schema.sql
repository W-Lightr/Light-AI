-- AI Chat Context Table (Direct SQL)
-- Run this SQL directly in your database if not using Flyway/Liquibase

-- For MySQL 8.0+
CREATE TABLE IF NOT EXISTS AI_CHAT_CONTEXT (
    id VARCHAR(255) PRIMARY KEY DEFAULT (UUID()),
    conversation_id VARCHAR(255) NOT NULL,
    content TEXT NOT NULL,
    type VARCHAR(50) NOT NULL,
    timestamp TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_conversation_id (conversation_id),
    INDEX idx_timestamp (timestamp)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
