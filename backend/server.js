const express = require('express');
const { Pool } = require('pg');

const app = express();
app.use(express.json());

const pool = new Pool({ connectionString: process.env.DATABASE_URL });
const SPAM_THRESHOLD = 5;

app.get('/api/v1/lookup/:number', async (req, res) => {
    const e164Number = decodeURIComponent(req.params.number);
    try {
        const result = await pool.query(
            'SELECT e164_number, caller_name, category, location_label, spam_score, is_verified FROM phone_directory WHERE e164_number = $1',
            [e164Number]
        );

        if (result.rows.length === 0) {
            return res.status(404).json({ found: false });
        }

        const record = result.rows[0];
        res.json({
            found: true,
            name: record.caller_name,
            category: record.category,
            locationLabel: record.location_label,
            isSpam: record.spam_score >= SPAM_THRESHOLD,
            spamScore: record.spam_score,
            isVerified: record.is_verified
        });
    } catch (err) {
        res.status(500).json({ error: 'Database lookup failed' });
    }
});

app.post('/api/v1/report', async (req, res) => {
    const { e164Number, suggestedName, category, locationLabel, deviceHash, reason } = req.body;
    const client = await pool.connect();

    try {
        await client.query('BEGIN');

        await client.query(
            `INSERT INTO phone_directory (e164_number, caller_name, category, location_label)
             VALUES ($1, $2, $3, $4)
             ON CONFLICT (e164_number) DO NOTHING`,
            [e164Number, suggestedName || 'Suspected Spam', category || 'Spam', locationLabel || null]
        );

        const reportRes = await client.query(
            `INSERT INTO spam_reports (e164_number, reporter_device_hash, reason)
             VALUES ($1, $2, $3)
             ON CONFLICT DO NOTHING RETURNING id`,
            [e164Number, deviceHash, reason]
        );

        if (reportRes.rowCount > 0) {
            await client.query(
                `UPDATE phone_directory
                 SET spam_score = spam_score + 1,
                     category = 'Spam',
                     location_label = COALESCE(phone_directory.location_label, $2),
                     updated_at = NOW()
                 WHERE e164_number = $1`,
                [e164Number, locationLabel || null]
            );
        }

        await client.query('COMMIT');
        res.json({ success: true });
    } catch (err) {
        await client.query('ROLLBACK');
        res.status(500).json({ error: 'Failed to submit report' });
    } finally {
        client.release();
    }
});

const port = process.env.PORT || 3000;
app.listen(port, () => console.log(`CallerID API running on port ${port}`));
