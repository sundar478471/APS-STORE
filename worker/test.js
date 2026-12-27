import worker from './src/index.js';
import assert from 'node:assert';
import test from 'node:test';

class MockD1Database {
  constructor() {
    this.rateLimits = new Map();
  }
  prepare(query) {
    const self = this;
    return {
      args: [],
      bind(...args) {
        this.args = args;
        return this;
      },
      async run() {
        if (query.includes("INSERT OR REPLACE") && query.includes("rate_limits")) {
          const key = this.args[0];
          const windowStart = this.args[1];
          self.rateLimits.set(key, { count: 1, window_start: windowStart });
        } else if (query.includes("UPDATE rate_limits")) {
          const key = this.args[0];
          const windowStart = this.args[1];
          const existing = self.rateLimits.get(key);
          if (existing && existing.window_start === windowStart) {
            existing.count += 1;
            self.rateLimits.set(key, existing);
          }
        }
        return { success: true };
      },
      async first() {
        if (query.includes("FROM rate_limits")) {
          const key = this.args[0];
          return self.rateLimits.get(key) || null;
        }
        if (query.includes("FROM users")) {
          return { email: "test@gmail.com", full_name: "Test User", is_active: 1 };
        }
        return null;
      },
      async all() {
        if (query.includes("FROM users")) {
          return { results: [{ email: "test@gmail.com", full_name: "Test User", is_active: 1 }] };
        }
        return { results: [] };
      }
    };
  }
}

test('Cloudflare Worker Rate Limiter - Auth Endpoint Throttling', async () => {
  const db = new MockD1Database();
  const env = { DB: db };
  const url = "https://abirami-paper-stores-api.alagappan3580.workers.dev/api/v1/auth/forgot-password";

  // Make 5 successful requests
  for (let i = 0; i < 5; i++) {
    const req = new Request(url, {
      method: "POST",
      headers: { "CF-Connecting-IP": "192.168.1.100", "Content-Type": "application/json" },
      body: JSON.stringify({ email: "test@gmail.com" })
    });
    const res = await worker.fetch(req, env);
    assert.notStrictEqual(res.status, 429);
  }

  // 6th request should be throttled with HTTP 429
  const req6 = new Request(url, {
    method: "POST",
    headers: { "CF-Connecting-IP": "192.168.1.100", "Content-Type": "application/json" },
    body: JSON.stringify({ email: "test@gmail.com" })
  });
  const res6 = await worker.fetch(req6, env);
  assert.strictEqual(res6.status, 429);
  const data = await res6.json();
  assert.strictEqual(data.error, "Too many requests. Please try again later.");
});

test('Cloudflare Worker Rate Limiter - Sequential Requests Exceeding Limit', async () => {
  const db = new MockD1Database();
  const env = { DB: db };
  const url = "https://abirami-paper-stores-api.alagappan3580.workers.dev/api/v1/auth/forgot-password";

  // Make 5 requests (allowed)
  for (let i = 0; i < 5; i++) {
    const res = await worker.fetch(new Request(url, {
      method: "POST",
      headers: { "CF-Connecting-IP": "10.0.0.2", "Content-Type": "application/json" },
      body: JSON.stringify({ email: "test@gmail.com" })
    }), env);
    assert.notStrictEqual(res.status, 429);
  }

  // Next 3 requests should all return 429
  for (let i = 0; i < 3; i++) {
    const res = await worker.fetch(new Request(url, {
      method: "POST",
      headers: { "CF-Connecting-IP": "10.0.0.2", "Content-Type": "application/json" },
      body: JSON.stringify({ email: "test@gmail.com" })
    }), env);
    assert.strictEqual(res.status, 429);
  }
});

test('Cloudflare Worker Backup / Sync Endpoint - Upserts and Deletes', async () => {
  const db = new MockD1Database();
  const env = { DB: db };
  const url = "https://abirami-paper-stores-api.alagappan3580.workers.dev/api/v1/backup";

  const payload = {
    categories: [{ id: 1, name: "Ledger", description: "Ledger books" }],
    brands: [{ id: 1, name: "JK Paper" }],
    units: [{ id: 1, name: "Piece", symbol: "Pc" }],
    items: [{ id: 1, code: "JK-A4", name: "A4 Paper", categoryId: 1, unitId: 1, gsm: 75 }],
    adjustments: [{ id: 1, transaction_no: "AD-001", client_request_id: "req-1", item_id: 1, quantity: 5, adjustment_type: "ADD", previous_stock: 10, new_stock: 15, created_by: "admin" }],
    sales_transactions: [{ id: 1, transaction_no: "SL-001", client_request_id: "req-2", item_id: 1, quantity: 2, total_amount: 200, created_by: "admin" }],
    inward_transactions: [],
    outward_transactions: [],
    return_transactions: [],
    receipt_transactions: [],
    transfer_transactions: [],
    transaction_counters: [{ prefix: "SL", current_number: 1 }],
    users: [{ id: 1, uid: "uid1", username: "admin", email: "admin@gmail.com", fullName: "Admin", role: "ADMIN" }]
  };

  const req = new Request(url, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(payload)
  });

  const res = await worker.fetch(req, env);
  assert.strictEqual(res.status, 200);
  const data = await res.json();
  assert.strictEqual(data.success, true);
  assert.strictEqual(data.synced, true);
  assert.strictEqual(data.stats.items, 1);
  assert.strictEqual(data.stats.sales_transactions, 1);
  assert.strictEqual(data.stats.adjustments, 1);
});


