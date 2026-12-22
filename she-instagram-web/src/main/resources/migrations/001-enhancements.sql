CREATE TABLE IF NOT EXISTS web_account_state (
 username VARCHAR(30) PRIMARY KEY, email_verified BOOLEAN NOT NULL DEFAULT FALSE,
 suspended BOOLEAN NOT NULL DEFAULT FALSE,
 FOREIGN KEY (username) REFERENCES web_users(username) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS web_email_challenges (
 mailbox_key CHAR(64) PRIMARY KEY, ticket CHAR(43) NOT NULL, code_digest CHAR(64) NOT NULL,
 expires_ms BIGINT NOT NULL, resend_ms BIGINT NOT NULL, window_ms BIGINT NOT NULL,
 sends INT NOT NULL, attempts INT NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS web_otp_send_limits (
 address_key CHAR(64) PRIMARY KEY, window_ms BIGINT NOT NULL, sends INT NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS web_admins (
 username VARCHAR(30) PRIMARY KEY, password_hash VARCHAR(255) NOT NULL, role VARCHAR(10) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS web_admin_attempts (
 bucket CHAR(64) PRIMARY KEY, window_ms BIGINT NOT NULL, attempts INT NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS web_admin_audit (
 id CHAR(36) PRIMARY KEY, administrator VARCHAR(30) NOT NULL, action VARCHAR(35) NOT NULL,
 target VARCHAR(64) NOT NULL, occurred_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
 INDEX (occurred_at, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS web_kyc_requests (
 id CHAR(36) PRIMARY KEY, username VARCHAR(30) NOT NULL, status VARCHAR(10) NOT NULL,
 selfie BOOLEAN NOT NULL, cnic_pair BOOLEAN NOT NULL, reason VARCHAR(300) NOT NULL DEFAULT '',
 submitted_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
 reviewed_at TIMESTAMP(3) NULL DEFAULT NULL, reviewer VARCHAR(30),
 INDEX (username, submitted_at, id), INDEX (status, submitted_at, id),
 FOREIGN KEY (username) REFERENCES web_users(username) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS web_videos (
 post_id CHAR(36) PRIMARY KEY, byte_length INT NOT NULL,
 FOREIGN KEY (post_id) REFERENCES web_posts(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS web_video_chunks (
 post_id CHAR(36) NOT NULL, position INT NOT NULL, payload MEDIUMBLOB NOT NULL, PRIMARY KEY (post_id, position),
 FOREIGN KEY (post_id) REFERENCES web_videos(post_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS web_photo_previews (
 post_id CHAR(36) NOT NULL, position INT NOT NULL, preview MEDIUMBLOB NOT NULL, PRIMARY KEY (post_id, position),
 FOREIGN KEY (post_id, position) REFERENCES web_photos(post_id, position) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS web_comment_replies (
 reply_id BIGINT PRIMARY KEY, parent_id BIGINT NOT NULL, depth INT NOT NULL, INDEX (parent_id),
 FOREIGN KEY (reply_id) REFERENCES web_comments(id) ON DELETE CASCADE,
 FOREIGN KEY (parent_id) REFERENCES web_comments(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS web_conversations (
 id CHAR(36) PRIMARY KEY, first_user VARCHAR(30) NOT NULL, second_user VARCHAR(30) NOT NULL,
 updated_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3), UNIQUE (first_user,second_user),
 INDEX (first_user,updated_at), INDEX (second_user,updated_at),
 FOREIGN KEY (first_user) REFERENCES web_users(username) ON DELETE CASCADE,
 FOREIGN KEY (second_user) REFERENCES web_users(username) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS web_messages (
 id CHAR(36) PRIMARY KEY, conversation_id CHAR(36) NOT NULL, sender VARCHAR(30) NOT NULL,
 body VARCHAR(2000) NOT NULL, sent_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
 INDEX (conversation_id,sent_at,id),
 FOREIGN KEY (conversation_id) REFERENCES web_conversations(id) ON DELETE CASCADE,
 FOREIGN KEY (sender) REFERENCES web_users(username) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
