CREATE TABLE IF NOT EXISTS web_kyc_document_sets (
 request_id CHAR(36) PRIMARY KEY, consent_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
 consent_version VARCHAR(20) NOT NULL, expires_at TIMESTAMP(3) NOT NULL, erased_at TIMESTAMP(3) NULL DEFAULT NULL,
 INDEX (erased_at,expires_at),
 FOREIGN KEY (request_id) REFERENCES web_kyc_requests(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS web_kyc_documents (
 request_id CHAR(36) NOT NULL, slot VARCHAR(10) NOT NULL, nonce BINARY(12) NOT NULL, ciphertext MEDIUMBLOB NOT NULL,
 PRIMARY KEY (request_id,slot),
 FOREIGN KEY (request_id) REFERENCES web_kyc_document_sets(request_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
