const { Pool } = require('pg');
const path = require('path');
require('dotenv').config({ path: path.join(__dirname, '../.env') });

let isPgConnected = false;
let pool = null;

const pgConfig = process.env.DATABASE_URL
  ? {
      connectionString: process.env.DATABASE_URL,
      ssl: { rejectUnauthorized: false },
      connectionTimeoutMillis: 10000
    }
  : {
      host: process.env.DB_HOST || '127.0.0.1',
      port: parseInt(process.env.DB_PORT || '5432', 10),
      database: process.env.DB_NAME || 'qlphongtro',
      user: process.env.DB_USER || 'postgres',
      password: process.env.DB_PASSWORD || 'postgres',
      ssl: process.env.DB_SSL === 'true' ? { rejectUnauthorized: false } : false,
      connectionTimeoutMillis: 10000
    };

// Compatibility collections are empty; PostgreSQL is required at startup.
const memoryStore = { users: [], rooms: [], tenants: [], contracts: [], contract_tenants: [], services: [], meter_readings: [], invoices: [], invoice_items: [], payments: [] };

async function autoMigrate(client) {
  try {
    await client.query(`
ALTER TABLE users DROP CONSTRAINT IF EXISTS users_role_check;
UPDATE users SET role = 'OWNER' WHERE role IS DISTINCT FROM 'OWNER';
ALTER TABLE users ALTER COLUMN role SET DEFAULT 'OWNER';
ALTER TABLE users ADD CONSTRAINT users_role_check CHECK (role = 'OWNER');
      ALTER TABLE rooms ADD COLUMN IF NOT EXISTS user_id BIGINT REFERENCES users(id) ON DELETE CASCADE;
      ALTER TABLE tenants ADD COLUMN IF NOT EXISTS user_id BIGINT REFERENCES users(id) ON DELETE CASCADE;
      ALTER TABLE services ADD COLUMN IF NOT EXISTS user_id BIGINT REFERENCES users(id) ON DELETE CASCADE;
      ALTER TABLE contracts ADD COLUMN IF NOT EXISTS user_id BIGINT REFERENCES users(id) ON DELETE CASCADE;
      ALTER TABLE invoices ADD COLUMN IF NOT EXISTS user_id BIGINT REFERENCES users(id) ON DELETE CASCADE;
      ALTER TABLE meter_readings ADD COLUMN IF NOT EXISTS user_id BIGINT REFERENCES users(id) ON DELETE CASCADE;

      UPDATE rooms SET user_id = 1 WHERE user_id IS NULL;
      UPDATE tenants SET user_id = 1 WHERE user_id IS NULL;
      UPDATE services SET user_id = 1 WHERE user_id IS NULL;
      UPDATE contracts SET user_id = 1 WHERE user_id IS NULL;
      UPDATE invoices SET user_id = 1 WHERE user_id IS NULL;
      UPDATE meter_readings SET user_id = 1 WHERE user_id IS NULL;

      DO $$
      BEGIN
          IF EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'rooms_room_code_key') THEN
              ALTER TABLE rooms DROP CONSTRAINT rooms_room_code_key;
          END IF;
          IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'uq_rooms_user_room_code') THEN
              ALTER TABLE rooms ADD CONSTRAINT uq_rooms_user_room_code UNIQUE (user_id, room_code);
          END IF;
      END $$;
    `);
    await client.query(require('fs').readFileSync(require('path').join(__dirname, '../../database/invoice_period_guard.sql'), 'utf8'));
    await client.query(require('fs').readFileSync(require('path').join(__dirname, '../../database/invoice_readiness_guard.sql'), 'utf8'));
    console.log('[Database] Auto-migration: Cấu hình Multi-Tenant phân quyền dữ liệu THÀNH CÔNG!');
  } catch (mErr) {
    console.warn('[Database] Cảnh báo auto-migration:', mErr.message);
    throw mErr;
  }
}

async function initDb() {
  // The WSL PostgreSQL helper is for local Windows development only.
  // In Docker, PostgreSQL is a separate service and WSL is unavailable.
  if (!process.env.DATABASE_URL && process.env.NODE_ENV !== 'production') {
    try {
      const { spawn, execSync } = require('child_process');
      const keepalive = spawn('wsl', ['-d', 'Ubuntu', 'sleep', 'infinity'], { detached: true, stdio: 'ignore' });
      keepalive.unref();
      execSync('wsl -d Ubuntu -u root service postgresql start', { stdio: 'ignore', timeout: 5000 });
    } catch (_) {}
  }

  pool = new Pool(pgConfig);

  let lastErr = null;
  for (let attempt = 1; attempt <= 3; attempt++) {
    try {
      const client = await pool.connect();
      const res = await client.query('SELECT NOW()');
      await autoMigrate(client);
      client.release();
      isPgConnected = true;
      console.log('[Database] Kết nối PostgreSQL THÀNH CÔNG tại:', res.rows[0].now);
      return;
    } catch (err) {
      lastErr = err;
      if (attempt < 3) {
        await new Promise(r => setTimeout(r, 1500));
      }
    }
  }

  isPgConnected = false;
  const errorDetails = (lastErr && lastErr.errors && lastErr.errors.length)
    ? lastErr.errors.map(e => e.message || e.code).join(', ')
    : (lastErr ? (lastErr.message || lastErr.code) : 'ECONNREFUSED');
  console.warn(`[Database] Không thể kết nối trực tiếp đến PostgreSQL (${errorDetails}).`);
  throw new Error('PostgreSQL unavailable: ' + errorDetails);
}


async function query(text, params) {
  if (isPgConnected && pool) {
    return pool.query(text, params);
  }
  throw new Error('PostgreSQL is not connected');
}

async function withTransaction(work) {
  if (!isPgConnected || !pool) throw new Error('PostgreSQL is not connected');
  const client=await pool.connect();
  try {
    await client.query('BEGIN');
    const result=await work(client);
    await client.query('COMMIT');
    return result;
  } catch(error) {
    await client.query('ROLLBACK');
    throw error;
  } finally {client.release();}
}
module.exports = {
  withTransaction,
  initDb,
  query,
  get isConnected() { return isPgConnected; },
  getPool: () => pool,
  memoryStore
};
