-- ============================================================
-- ABIRAMI PAPER STORES - CLOUDFLARE D1 DATABASE SCHEMA
-- ============================================================

-- 1. USERS TABLE
CREATE TABLE IF NOT EXISTS users (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    uid TEXT UNIQUE NOT NULL,
    username TEXT UNIQUE NOT NULL,
    email TEXT UNIQUE,
    full_name TEXT NOT NULL,
    mobile_number TEXT,
    password_hash TEXT NOT NULL,
    role TEXT NOT NULL CHECK(role IN ('ADMIN', 'STAFF', 'USER')) DEFAULT 'STAFF',
    assigned_permissions TEXT,
    is_active INTEGER NOT NULL DEFAULT 1 CHECK(is_active IN (0, 1)),
    created_at INTEGER NOT NULL DEFAULT (unixepoch() * 1000),
    last_login INTEGER
);

-- 2. CATEGORIES TABLE
CREATE TABLE IF NOT EXISTS categories (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    name TEXT NOT NULL UNIQUE,
    description TEXT DEFAULT '',
    is_active INTEGER NOT NULL DEFAULT 1 CHECK(is_active IN (0, 1))
);

-- 3. BRANDS TABLE
CREATE TABLE IF NOT EXISTS brands (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    name TEXT NOT NULL UNIQUE,
    is_active INTEGER NOT NULL DEFAULT 1 CHECK(is_active IN (0, 1))
);

-- 4. UNITS TABLE
CREATE TABLE IF NOT EXISTS units (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    name TEXT NOT NULL UNIQUE,
    symbol TEXT NOT NULL UNIQUE,
    is_active INTEGER NOT NULL DEFAULT 1 CHECK(is_active IN (0, 1))
);

-- 5. PAPER ITEMS CATALOG TABLE
CREATE TABLE IF NOT EXISTS items (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    code TEXT NOT NULL,
    name TEXT NOT NULL,
    category_id INTEGER NOT NULL,
    brand_id INTEGER,
    unit_id INTEGER NOT NULL,
    gsm INTEGER NOT NULL DEFAULT 0,
    size TEXT DEFAULT '',
    shop_stock INTEGER NOT NULL DEFAULT 0 CHECK(shop_stock >= 0),
    godown_stock INTEGER NOT NULL DEFAULT 0 CHECK(godown_stock >= 0),
    minimum_stock INTEGER NOT NULL DEFAULT 10,
    is_active INTEGER NOT NULL DEFAULT 1 CHECK(is_active IN (0, 1)),
    created_at INTEGER NOT NULL DEFAULT (unixepoch() * 1000),
    updated_at INTEGER NOT NULL DEFAULT (unixepoch() * 1000),
    FOREIGN KEY (category_id) REFERENCES categories(id),
    FOREIGN KEY (brand_id) REFERENCES brands(id),
    FOREIGN KEY (unit_id) REFERENCES units(id)
);

-- 6. STOCK TRANSACTIONS LEDGER TABLE
CREATE TABLE IF NOT EXISTS transactions (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    transaction_code TEXT NOT NULL UNIQUE,
    client_request_id TEXT NOT NULL UNIQUE,
    timestamp INTEGER NOT NULL DEFAULT (unixepoch() * 1000),
    item_id INTEGER NOT NULL,
    item_code TEXT NOT NULL,
    item_name TEXT NOT NULL,
    transaction_type TEXT NOT NULL CHECK(
        transaction_type IN (
            'OPENING_STOCK',
            'STOCK_ENTRY',
            'SALE',
            'RETURN',
            'GODOWN_TO_SHOP_TRANSFER',
            'ADJUSTMENT_ADD',
            'ADJUSTMENT_SUBTRACT',
            'REVERSAL'
        )
    ),
    sale_type TEXT CHECK(sale_type IN ('RETAIL_SALE', 'WHOLESALE_SALE', 'OFFICE_USE', 'SAMPLE', 'DAMAGED', 'OTHER')),
    location TEXT CHECK(location IN ('SHOP', 'GODOWN')),
    source_location TEXT CHECK(source_location IN ('SHOP', 'GODOWN')),
    destination_location TEXT CHECK(destination_location IN ('SHOP', 'GODOWN')),
    quantity INTEGER NOT NULL CHECK(quantity > 0),
    shop_stock_before INTEGER NOT NULL,
    shop_stock_after INTEGER NOT NULL,
    godown_stock_before INTEGER NOT NULL,
    godown_stock_after INTEGER NOT NULL,
    user_id INTEGER NOT NULL,
    username TEXT NOT NULL,
    user_role TEXT NOT NULL,
    remarks TEXT DEFAULT '',
    reference_id TEXT,
    is_reversed INTEGER NOT NULL DEFAULT 0 CHECK(is_reversed IN (0, 1)),
    reversed_transaction_id INTEGER,
    FOREIGN KEY (item_id) REFERENCES items(id),
    FOREIGN KEY (user_id) REFERENCES users(id),
    FOREIGN KEY (reversed_transaction_id) REFERENCES transactions(id)
);

-- 7. TRANSACTION COUNTERS TABLE
CREATE TABLE IF NOT EXISTS transaction_counters (
    prefix TEXT PRIMARY KEY,
    current_number INTEGER NOT NULL DEFAULT 0
);

-- 8. NOTIFICATION LOGS TABLE
CREATE TABLE IF NOT EXISTS notification_logs (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    deduplication_key TEXT NOT NULL UNIQUE,
    timestamp INTEGER NOT NULL DEFAULT (unixepoch() * 1000)
);

-- 9. SHARED ITEMS TABLE
CREATE TABLE IF NOT EXISTS shared_items (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    title TEXT NOT NULL,
    description TEXT DEFAULT '',
    created_at INTEGER NOT NULL DEFAULT (unixepoch() * 1000)
);

-- INDEXES
CREATE INDEX IF NOT EXISTS idx_users_username ON users(username);
CREATE INDEX IF NOT EXISTS idx_users_email ON users(email);
CREATE INDEX IF NOT EXISTS idx_items_code ON items(code);
CREATE INDEX IF NOT EXISTS idx_items_category_id ON items(category_id);
CREATE INDEX IF NOT EXISTS idx_items_brand_id ON items(brand_id);
CREATE INDEX IF NOT EXISTS idx_items_active ON items(is_active);
CREATE INDEX IF NOT EXISTS idx_transactions_item_id ON transactions(item_id);
CREATE INDEX IF NOT EXISTS idx_transactions_timestamp ON transactions(timestamp DESC);
CREATE INDEX IF NOT EXISTS idx_transactions_type ON transactions(transaction_type);
CREATE INDEX IF NOT EXISTS idx_transactions_user_id ON transactions(user_id);
