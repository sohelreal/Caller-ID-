CREATE TABLE IF NOT EXISTS phone_directory (
    e164_number VARCHAR(20) PRIMARY KEY,
    caller_name VARCHAR(100) NOT NULL,
    category VARCHAR(50) DEFAULT 'Personal',
    location_label VARCHAR(120),
    spam_score INT DEFAULT 0,
    is_verified BOOLEAN DEFAULT FALSE,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS spam_reports (
    id SERIAL PRIMARY KEY,
    e164_number VARCHAR(20) REFERENCES phone_directory(e164_number) ON DELETE CASCADE,
    reporter_device_hash VARCHAR(64) NOT NULL,
    reason VARCHAR(100),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    UNIQUE(e164_number, reporter_device_hash)
);

INSERT INTO phone_directory (e164_number, caller_name, category, location_label, spam_score, is_verified)
VALUES
    ('+13065550199', 'Regina City Services', 'Business', 'Regina, SK', 0, TRUE),
    ('+18005550100', 'Aggressive Solar Promo', 'Spam', 'Toll-Free', 12, FALSE)
ON CONFLICT (e164_number) DO NOTHING;
