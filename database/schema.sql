CREATE DATABASE IF NOT EXISTS mydb;
USE mydb;

CREATE TABLE IF NOT EXISTS users (
    username VARCHAR(64) PRIMARY KEY,
    full_name VARCHAR(120) NOT NULL,
    email VARCHAR(160) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    cnic VARCHAR(13) UNIQUE,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS profiles (
    username VARCHAR(64) PRIMARY KEY,
    full_name VARCHAR(120) NOT NULL,
    bio TEXT,
    profile_photo VARCHAR(500),
    is_private BOOLEAN DEFAULT FALSE,
    followers TEXT,
    following TEXT,
    pending_requests TEXT,
    blocked_users TEXT,
    FOREIGN KEY (username) REFERENCES users(username) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS posts (
    id VARCHAR(64) PRIMARY KEY,
    username VARCHAR(64) NOT NULL,
    caption TEXT,
    image_paths TEXT,
    has_sepia BOOLEAN DEFAULT FALSE,
    sticker VARCHAR(64) DEFAULT 'None',
    liked_by TEXT,
    comments TEXT,
    timestamp_ms BIGINT NOT NULL,
    FOREIGN KEY (username) REFERENCES users(username) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS notifications (
    id INT AUTO_INCREMENT PRIMARY KEY,
    recipient VARCHAR(64) NOT NULL,
    message TEXT NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (recipient) REFERENCES users(username) ON DELETE CASCADE
);
