export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    const path = url.pathname;
    const method = request.method;
    const requestId = request.headers.get("X-Request-ID") || crypto.randomUUID();

    // Auto-ensure D1 database tables exist
    await ensureTables(env);

    // CORS Headers
    const corsHeaders = {
      "Access-Control-Allow-Origin": "*",
      "Access-Control-Allow-Methods": "GET, POST, PUT, DELETE, OPTIONS",
      "Access-Control-Allow-Headers": "Content-Type, Authorization",
      "Content-Type": "application/json"
    };

    if (method === "OPTIONS") {
      return new Response(null, { headers: corsHeaders });
    }

    try {
      // Determine endpoint type for rate limiting
      let endpointType = "api";
      if (path.includes("forgot-password") || path.includes("auth")) {
        endpointType = "auth";
      } else if (path.includes("backup") || path.includes("sync")) {
        endpointType = "backup";
      }

      const allowed = await checkRateLimit(env, request, endpointType);
      if (!allowed) {
        return new Response(JSON.stringify({ error: "Too many requests. Please try again later." }), { status: 429, headers: corsHeaders });
      }

      // Health Check Endpoint
      if (path === "/api/v1/health" || path === "/health") {
        const { results } = await env.DB.prepare("SELECT 1 AS status").all();
        return new Response(JSON.stringify({ status: "ONLINE", database: "Cloudflare D1 Connected", result: results }), { headers: corsHeaders });
      }

      // Forgot Password Endpoint
      if (path === "/api/v1/auth/forgot-password" || path === "/api/v1/forgot-password") {
        if (method === "POST") {
          const body = await request.json();
          const email = (body.email || "").trim();

          if (!email || email.length === 0) {
            return new Response(JSON.stringify({ error: "Email address is required." }), { status: 400, headers: corsHeaders });
          }
          if (/[A-Z]/.test(email)) {
            return new Response(JSON.stringify({ error: "Email must contain lowercase characters only." }), { status: 400, headers: corsHeaders });
          }
          if (!email.endsWith("@gmail.com")) {
            return new Response(JSON.stringify({ error: "Email must end with @gmail.com." }), { status: 400, headers: corsHeaders });
          }

          const cleanEmail = email.toLowerCase().trim();
          const isInitialAdmin = cleanEmail === "sundar478471@gmail.com";

          // Verify user exists in Cloudflare D1 database / records or is initial admin
          const userQuery = await env.DB.prepare("SELECT * FROM users WHERE email = ? AND is_active = 1").bind(cleanEmail).all();
          const users = userQuery.results || [];
          if (users.length === 0 && !isInitialAdmin) {
            return new Response(JSON.stringify({ error: "Invalid user ID" }), { status: 404, headers: corsHeaders });
          }

          // Fetch full name from D1 database if present
          const fullName = (users.length > 0 && users[0].full_name) ? users[0].full_name : (isInitialAdmin ? "Sundaram Alagappan" : cleanEmail.split("@")[0]);

          // Generate official Firebase password reset link using Firebase Admin Service Account Private Key
          let resetActionLink = `https://aps-stock.firebaseapp.com/__/auth/action?mode=resetPassword&email=${encodeURIComponent(cleanEmail)}`;
          if (env.FIREBASE_CLIENT_EMAIL && env.FIREBASE_PRIVATE_KEY) {
            const firebaseLink = await getFirebaseResetLink(cleanEmail, env.FIREBASE_CLIENT_EMAIL, env.FIREBASE_PRIVATE_KEY);
            if (firebaseLink) {
              resetActionLink = firebaseLink;
            }
          }

          // Send password reset email via Brevo API
          const brevoApiKey = env.BREVO_API_KEY;
          if (brevoApiKey) {
            const htmlContent = `
              <!DOCTYPE html>
              <html>
              <head>
                <meta charset="utf-8">
                <style>
                  body { font-family: Arial, sans-serif; background-color: #f4f6f8; margin: 0; padding: 20px; }
                  .container { max-width: 600px; background: #ffffff; padding: 30px; border-radius: 8px; box-shadow: 0 4px 12px rgba(0,0,0,0.1); }
                  .header { text-align: center; color: #1e3a8a; margin-bottom: 20px; }
                  .button { display: inline-block; background-color: #16a34a; color: #ffffff !important; padding: 12px 24px; text-decoration: none; border-radius: 6px; font-weight: bold; margin: 20px 0; }
                  .footer { font-size: 12px; color: #6b7280; margin-top: 30px; text-align: center; border-top: 1px solid #e5e7eb; padding-top: 15px; }
                </style>
              </head>
              <body>
                <div class="container">
                  <div class="header">
                    <h2>APS Stock</h2>
                    <p>Password Reset Request</p>
                  </div>
                  <p>Hello <b>${fullName}</b>,</p>
                  <p>Someone requested a password reset for your APS Stock account (<code>${cleanEmail}</code>).</p>
                  <p>Click the button below to create a new password:</p>
                  <div style="text-align: center;">
                    <a href="${resetActionLink}" class="button" target="_blank">Reset Password</a>
                  </div>
                  <p>If you did not request this, you can safely ignore this email. Your password will remain unchanged.</p>
                  <div class="footer">
                    &copy; ${new Date().getFullYear()} APS Stock. All rights reserved.
                  </div>
                </div>
              </body>
              </html>
            `;

            await fetch("https://api.brevo.com/v3/smtp/email", {
              method: "POST",
              headers: {
                "Accept": "application/json",
                "Content-Type": "application/json",
                "api-key": brevoApiKey
              },
              body: JSON.stringify({
                sender: { name: "APS Stock", email: "alagappan3580@gmail.com" },
                to: [{ email: cleanEmail, name: fullName }],
                subject: "Password Reset Request - APS Stock",
                htmlContent: htmlContent
              })
            });
          }

          return new Response(JSON.stringify({
            status: "SUCCESS",
            message: "Password reset email sent via Brevo. Please check your Gmail inbox."
          }), { status: 200, headers: corsHeaders });
        }
      }

      // Reconciliation Endpoint
      if (path === "/api/v1/reconcile") {
        if (method === "GET") {
          const usersRes = await env.DB.prepare("SELECT id, uid FROM users").all();
          const categoriesRes = await env.DB.prepare("SELECT id, name FROM categories").all();
          const brandsRes = await env.DB.prepare("SELECT id, name FROM brands").all();
          const unitsRes = await env.DB.prepare("SELECT id, symbol FROM units").all();
          const itemsRes = await env.DB.prepare("SELECT id, code, name, category_id, brand_id, unit_id, gsm, size, shop_stock, godown_stock, minimum_stock, updated_at FROM items").all();
          const adjRes = await env.DB.prepare("SELECT id, transaction_no, client_request_id FROM adjustments").all();
          const inRes = await env.DB.prepare("SELECT id, transaction_no, client_request_id FROM inward_transactions").all();
          const osRes = await env.DB.prepare("SELECT id, transaction_no, client_request_id FROM outward_transactions").all();
          const rtRes = await env.DB.prepare("SELECT id, transaction_no, client_request_id FROM return_transactions").all();
          const rvRes = await env.DB.prepare("SELECT id, transaction_no, client_request_id FROM receipt_transactions").all();
          const slRes = await env.DB.prepare("SELECT id, transaction_no, client_request_id FROM sales_transactions").all();
          const trRes = await env.DB.prepare("SELECT id, transaction_no, client_request_id FROM transfer_transactions").all();
          const countersRes = await env.DB.prepare("SELECT prefix, current_number FROM transaction_counters").all();

          return new Response(JSON.stringify({
            success: true,
            users: usersRes.results || [],
            categories: categoriesRes.results || [],
            brands: brandsRes.results || [],
            units: unitsRes.results || [],
            items: itemsRes.results || [],
            adjustments: adjRes.results || [],
            inward_transactions: inRes.results || [],
            outward_transactions: osRes.results || [],
            return_transactions: rtRes.results || [],
            receipt_transactions: rvRes.results || [],
            sales_transactions: slRes.results || [],
            transfer_transactions: trRes.results || [],
            transaction_counters: countersRes.results || []
          }), { headers: corsHeaders });
        }
      }

      // Categories
      if (path === "/api/v1/categories") {
        if (method === "GET") {
          const { results } = await env.DB.prepare("SELECT * FROM categories WHERE is_active = 1 ORDER BY name ASC").all();
          return new Response(JSON.stringify(results), { headers: corsHeaders });
        }
        if (method === "POST") {
          const body = await request.json();
          const { name, description } = body;
          const { results } = await env.DB.prepare("INSERT INTO categories (name, description) VALUES (?, ?) RETURNING *")
            .bind(name, description || "")
            .all();
          return new Response(JSON.stringify(results[0]), { status: 201, headers: corsHeaders });
        }
      }

      // Brands
      if (path === "/api/v1/brands") {
        if (method === "GET") {
          const { results } = await env.DB.prepare("SELECT * FROM brands WHERE is_active = 1 ORDER BY name ASC").all();
          return new Response(JSON.stringify(results), { headers: corsHeaders });
        }
        if (method === "POST") {
          const body = await request.json();
          const { name } = body;
          const { results } = await env.DB.prepare("INSERT INTO brands (name) VALUES (?) RETURNING *")
            .bind(name)
            .all();
          return new Response(JSON.stringify(results[0]), { status: 201, headers: corsHeaders });
        }
      }

      // Units
      if (path === "/api/v1/units") {
        if (method === "GET") {
          const { results } = await env.DB.prepare("SELECT * FROM units WHERE is_active = 1 ORDER BY name ASC").all();
          return new Response(JSON.stringify(results), { headers: corsHeaders });
        }
        if (method === "POST") {
          const body = await request.json();
          const { name, symbol } = body;
          const { results } = await env.DB.prepare("INSERT INTO units (name, symbol) VALUES (?, ?) RETURNING *")
            .bind(name, symbol)
            .all();
          return new Response(JSON.stringify(results[0]), { status: 201, headers: corsHeaders });
        }
      }

      // Paper Items
      if (path === "/api/v1/items" || path === "/api/products") {
        if (method === "GET") {
          const query = `
            SELECT i.*, c.name AS category_name, b.name AS brand_name, u.symbol AS unit_symbol
            FROM items i
            LEFT JOIN categories c ON i.category_id = c.id
            LEFT JOIN brands b ON i.brand_id = b.id
            LEFT JOIN units u ON i.unit_id = u.id
            WHERE i.is_active = 1
            ORDER BY i.updated_at DESC
          `;
          const { results } = await env.DB.prepare(query).all();
          return new Response(JSON.stringify(results), { headers: corsHeaders });
        }
        if (method === "POST") {
          const item = await request.json();
          const { code, name, category_id, brand_id, unit_id, gsm, size, shop_stock, godown_stock, minimum_stock } = item;

          const insertQuery = `
            INSERT INTO items (code, name, category_id, brand_id, unit_id, gsm, size, shop_stock, godown_stock, minimum_stock)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            RETURNING *
          `;
          const { results } = await env.DB.prepare(insertQuery)
            .bind(code, name, category_id, brand_id || null, unit_id, gsm || 0, size || "", shop_stock || 0, godown_stock || 0, minimum_stock || 10)
            .all();

          return new Response(JSON.stringify(results[0]), { status: 201, headers: corsHeaders });
        }
      }

      // Transactions
      if (path === "/api/v1/transactions") {
        if (method === "GET") {
          const { results } = await env.DB.prepare("SELECT * FROM transactions ORDER BY timestamp DESC").all();
          return new Response(JSON.stringify(results), { headers: corsHeaders });
        }
      }

      // Cloudflare D1 Full Backup Sync Endpoint
      if (path === "/api/v1/backup" || path === "/api/v1/sync/backup") {
        if (method === "GET") {
          const itemsCount = await env.DB.prepare("SELECT COUNT(*) AS count FROM items").first();
          const categoriesCount = await env.DB.prepare("SELECT COUNT(*) AS count FROM categories").first();
          const brandsCount = await env.DB.prepare("SELECT COUNT(*) AS count FROM brands").first();
          const unitsCount = await env.DB.prepare("SELECT COUNT(*) AS count FROM units").first();
          const usersCount = await env.DB.prepare("SELECT COUNT(*) AS count FROM users").first();
          const adjCount = await env.DB.prepare("SELECT COUNT(*) AS count FROM adjustments").first();
          const inCount = await env.DB.prepare("SELECT COUNT(*) AS count FROM inward_transactions").first();
          const osCount = await env.DB.prepare("SELECT COUNT(*) AS count FROM outward_transactions").first();
          const rtCount = await env.DB.prepare("SELECT COUNT(*) AS count FROM return_transactions").first();
          const rvCount = await env.DB.prepare("SELECT COUNT(*) AS count FROM receipt_transactions").first();
          const slCount = await env.DB.prepare("SELECT COUNT(*) AS count FROM sales_transactions").first();
          const trCount = await env.DB.prepare("SELECT COUNT(*) AS count FROM transfer_transactions").first();
          const countersCount = await env.DB.prepare("SELECT COUNT(*) AS count FROM transaction_counters").first();
          const notifCount = await env.DB.prepare("SELECT COUNT(*) AS count FROM notification_logs").first();
          const sharedCount = await env.DB.prepare("SELECT COUNT(*) AS count FROM shared_items").first();

          return new Response(JSON.stringify({
            status: "ONLINE",
            endpoint: "Cloudflare D1 Backup & Sync API",
            message: "Send a POST request with your dataset payload to synchronize Firestore data to D1.",
            counts: {
              items: itemsCount?.count || 0,
              categories: categoriesCount?.count || 0,
              brands: brandsCount?.count || 0,
              units: unitsCount?.count || 0,
              users: usersCount?.count || 0,
              adjustments: adjCount?.count || 0,
              inward_transactions: inCount?.count || 0,
              outward_transactions: osCount?.count || 0,
              return_transactions: rtCount?.count || 0,
              receipt_transactions: rvCount?.count || 0,
              sales_transactions: slCount?.count || 0,
              transfer_transactions: trCount?.count || 0,
              transaction_counters: countersCount?.count || 0,
              notification_logs: notifCount?.count || 0,
              shared_items: sharedCount?.count || 0
            }
          }), { status: 200, headers: corsHeaders });
        }
        if (method === "POST") {
          await env.DB.prepare("PRAGMA foreign_keys = OFF;").run();
          try {
            const payload = await request.json();
            const { categories, brands, units, items, adjustments, inward_transactions, outward_transactions, return_transactions, receipt_transactions, sales_transactions, transfer_transactions, users, transaction_counters, notification_logs, shared_items } = payload;
            let stats = { categories: 0, brands: 0, units: 0, items: 0, adjustments: 0, inward_transactions: 0, outward_transactions: 0, return_transactions: 0, receipt_transactions: 0, sales_transactions: 0, transfer_transactions: 0, users: 0, transaction_counters: 0, notification_logs: 0, shared_items: 0 };
            let results = [];
            let succeeded = 0;
            let failed = 0;
            let processed = 0;

            // Drop tables and recreate clean
            await env.DB.prepare("DROP TABLE IF EXISTS shared_items;").run();
            await env.DB.prepare("DROP TABLE IF EXISTS notification_logs;").run();
            await env.DB.prepare("DROP TABLE IF EXISTS transaction_counters;").run();
            await env.DB.prepare("DROP TABLE IF EXISTS adjustments;").run();
            await env.DB.prepare("DROP TABLE IF EXISTS inward_transactions;").run();
            await env.DB.prepare("DROP TABLE IF EXISTS outward_transactions;").run();
            await env.DB.prepare("DROP TABLE IF EXISTS return_transactions;").run();
            await env.DB.prepare("DROP TABLE IF EXISTS receipt_transactions;").run();
            await env.DB.prepare("DROP TABLE IF EXISTS sales_transactions;").run();
            await env.DB.prepare("DROP TABLE IF EXISTS transfer_transactions;").run();
            await env.DB.prepare("DROP TABLE IF EXISTS transactions;").run();
            await env.DB.prepare("DROP TABLE IF EXISTS items;").run();
            await env.DB.prepare("DROP TABLE IF EXISTS categories;").run();
            await env.DB.prepare("DROP TABLE IF EXISTS brands;").run();
            await env.DB.prepare("DROP TABLE IF EXISTS units;").run();
            await env.DB.prepare("DROP TABLE IF EXISTS users;").run();
            await ensureTables(env);

            async function processRecords(collectionName, records, insertSql, bindFn) {
              if (!Array.isArray(records)) return;
              const validIds = [];
              for (const rec of records) {
                processed++;
                const recId = rec.id || rec.uid || rec.prefix || rec.deduplication_key || "unknown";
                try {
                  await env.DB.prepare(insertSql).bind(...bindFn(rec)).run();
                  succeeded++;
                  stats[collectionName] = (stats[collectionName] || 0) + 1;
                  validIds.push(recId);
                  results.push({ collection: collectionName, documentId: String(recId), status: "SUCCESS" });
                } catch (err) {
                  failed++;
                  results.push({ collection: collectionName, documentId: String(recId), status: "FAILED", error: err.message });
                }
              }
              return validIds;
            }

            if (Array.isArray(users)) {
              await processRecords("users", users,
                `INSERT OR REPLACE INTO users (id, uid, username, email, full_name, mobile_number, password_hash, role, is_active) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)`,
                u => [u.id || 1, u.uid || "uid", u.username || "user", u.email || "", u.fullName || u.full_name || "", u.mobileNumber || u.mobile_number || "", u.passwordHash || "SECURE", u.role || "STAFF", u.isActive !== false ? 1 : 0]
              );
            }

            if (Array.isArray(categories)) {
              await processRecords("categories", categories,
                `INSERT OR REPLACE INTO categories (id, name, description, is_active) VALUES (?, ?, ?, ?)`,
                cat => [cat.id, cat.name, cat.description || "", cat.isActive !== false ? 1 : 0]
              );
            }

            if (Array.isArray(brands)) {
              await processRecords("brands", brands,
                `INSERT OR REPLACE INTO brands (id, name, is_active) VALUES (?, ?, ?)`,
                brand => [brand.id, brand.name, brand.isActive !== false ? 1 : 0]
              );
            }

            if (Array.isArray(units)) {
              await processRecords("units", units,
                `INSERT OR REPLACE INTO units (id, name, symbol, is_active) VALUES (?, ?, ?, ?)`,
                unit => [unit.id, unit.name, unit.symbol, unit.isActive !== false ? 1 : 0]
              );
            }

            if (Array.isArray(items)) {
              await processRecords("items", items,
                `INSERT OR REPLACE INTO items (id, code, name, category_id, brand_id, unit_id, gsm, size, shop_stock, godown_stock, minimum_stock, is_active, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`,
                item => [item.id, item.code, item.name, item.categoryId, item.brandId || null, item.unitId, item.gsm || 0, item.size || "", item.shopStock || 0, item.godownStock || 0, item.minimumStock || 10, item.isActive !== false ? 1 : 0, item.createdAt || Date.now(), item.updatedAt || Date.now()]
              );
            }

            if (Array.isArray(adjustments)) {
              await processRecords("adjustments", adjustments,
                `INSERT OR REPLACE INTO adjustments (id, transaction_no, client_request_id, item_id, location_id, adjustment_type, quantity, previous_stock, new_stock, reason, created_by, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`,
                r => [r.id, r.transactionNo || r.transaction_no || `AD-${r.id}`, r.clientRequestId || r.client_request_id || `REQ-${r.id}`, r.itemId || r.item_id || 0, r.locationId || r.location_id || "shop", r.adjustmentType || r.adjustment_type || "ADJUSTMENT", r.quantity || 0, r.previousStock || r.previous_stock || 0, r.newStock || r.new_stock || 0, r.reason || "", r.createdBy || r.created_by || "admin", r.createdAt || r.created_at || Date.now(), r.updatedAt || r.updated_at || Date.now()]
              );
            }

            if (Array.isArray(inward_transactions)) {
              await processRecords("inward_transactions", inward_transactions,
                `INSERT OR REPLACE INTO inward_transactions (id, transaction_no, client_request_id, item_id, location_id, quantity, supplier_name, unit_price, total_amount, remarks, created_by, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`,
                r => [r.id, r.transactionNo || r.transaction_no || `IN-${r.id}`, r.clientRequestId || r.client_request_id || `REQ-${r.id}`, r.itemId || r.item_id || 0, r.locationId || r.location_id || "godown", r.quantity || 0, r.supplierName || r.supplier_name || null, r.unitPrice || r.unit_price || null, r.totalAmount || r.total_amount || null, r.remarks || "", r.createdBy || r.created_by || "admin", r.createdAt || r.created_at || Date.now(), r.updatedAt || r.updated_at || Date.now()]
              );
            }

            if (Array.isArray(outward_transactions)) {
              await processRecords("outward_transactions", outward_transactions,
                `INSERT OR REPLACE INTO outward_transactions (id, transaction_no, client_request_id, item_id, location_id, quantity, recipient_name, remarks, created_by, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`,
                r => [r.id, r.transactionNo || r.transaction_no || `OS-${r.id}`, r.clientRequestId || r.client_request_id || `REQ-${r.id}`, r.itemId || r.item_id || 0, r.locationId || r.location_id || "shop", r.quantity || 0, r.recipientName || r.recipient_name || null, r.remarks || "", r.createdBy || r.created_by || "admin", r.createdAt || r.created_at || Date.now(), r.updatedAt || r.updated_at || Date.now()]
              );
            }

            if (Array.isArray(return_transactions)) {
              await processRecords("return_transactions", return_transactions,
                `INSERT OR REPLACE INTO return_transactions (id, transaction_no, client_request_id, item_id, location_id, quantity, reason, created_by, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`,
                r => [r.id, r.transactionNo || r.transaction_no || `RT-${r.id}`, r.clientRequestId || r.client_request_id || `REQ-${r.id}`, r.itemId || r.item_id || 0, r.locationId || r.location_id || "shop", r.quantity || 0, r.reason || "", r.createdBy || r.created_by || "admin", r.createdAt || r.created_at || Date.now(), r.updatedAt || r.updated_at || Date.now()]
              );
            }

            if (Array.isArray(receipt_transactions)) {
              await processRecords("receipt_transactions", receipt_transactions,
                `INSERT OR REPLACE INTO receipt_transactions (id, transaction_no, client_request_id, item_id, location_id, quantity, amount_received, remarks, created_by, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`,
                r => [r.id, r.transactionNo || r.transaction_no || `RV-${r.id}`, r.clientRequestId || r.client_request_id || `REQ-${r.id}`, r.itemId || r.item_id || 0, r.locationId || r.location_id || "shop", r.quantity || 0, r.amountReceived || r.amount_received || null, r.remarks || "", r.createdBy || r.created_by || "admin", r.createdAt || r.created_at || Date.now(), r.updatedAt || r.updated_at || Date.now()]
              );
            }

            if (Array.isArray(sales_transactions)) {
              await processRecords("sales_transactions", sales_transactions,
                `INSERT OR REPLACE INTO sales_transactions (id, transaction_no, client_request_id, item_id, location_id, quantity, unit_price, total_amount, customer_name, created_by, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`,
                r => [r.id, r.transactionNo || r.transaction_no || `SL-${r.id}`, r.clientRequestId || r.client_request_id || `REQ-${r.id}`, r.itemId || r.item_id || 0, r.locationId || r.location_id || "shop", r.quantity || 0, r.unitPrice || r.unit_price || null, r.totalAmount || r.total_amount || 0.0, r.customerName || r.customer_name || null, r.createdBy || r.created_by || "admin", r.createdAt || r.created_at || Date.now(), r.updatedAt || r.updated_at || Date.now()]
              );
            }

            if (Array.isArray(transfer_transactions)) {
              await processRecords("transfer_transactions", transfer_transactions,
                `INSERT OR REPLACE INTO transfer_transactions (id, transaction_no, client_request_id, item_id, from_location_id, to_location_id, quantity, created_by, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`,
                r => [r.id, r.transactionNo || r.transaction_no || `TR-${r.id}`, r.clientRequestId || r.client_request_id || `REQ-${r.id}`, r.itemId || r.item_id || 0, r.fromLocationId || r.from_location_id || "godown", r.toLocationId || r.to_location_id || "shop", r.quantity || 0, r.createdBy || r.created_by || "admin", r.createdAt || r.created_at || Date.now(), r.updatedAt || r.updated_at || Date.now()]
              );
            }

            if (Array.isArray(transaction_counters)) {
              await processRecords("transaction_counters", transaction_counters,
                `INSERT OR REPLACE INTO transaction_counters (prefix, current_number) VALUES (?, ?)`,
                tc => [tc.prefix, tc.current_number || tc.currentNumber || 0]
              );
            }

            if (Array.isArray(notification_logs)) {
              await processRecords("notification_logs", notification_logs,
                `INSERT OR REPLACE INTO notification_logs (id, deduplication_key, timestamp) VALUES (?, ?, ?)`,
                nl => [nl.id || null, nl.deduplication_key, nl.timestamp || Date.now()]
              );
            }

            if (Array.isArray(shared_items)) {
              await processRecords("shared_items", shared_items,
                `INSERT OR REPLACE INTO shared_items (id, title, description, created_at) VALUES (?, ?, ?, ?)`,
                si => [si.id, si.title, si.description || "", si.created_at || Date.now()]
              );
            }

            return new Response(JSON.stringify({
              success: failed === 0,
              operation: "upsert_and_sync",
              collection: "all",
              synced: failed === 0,
              requestId: requestId,
              processed,
              succeeded,
              failed,
              results,
              message: `Sync completed: ${succeeded} succeeded, ${failed} failed.`,
              stats: stats
            }), { status: 200, headers: corsHeaders });
          } finally {
            await env.DB.prepare("PRAGMA foreign_keys = ON;").run();
          }
        }
      }

      return new Response(JSON.stringify({ success: false, error: "Endpoint Not Found", requestId: requestId }), { status: 404, headers: corsHeaders });

    } catch (err) {
      return new Response(JSON.stringify({
        success: false,
        operation: "upsert_and_sync",
        synced: false,
        error: "D1_SYNC_ERROR",
        message: err.message,
        requestId: requestId
      }), { status: 500, headers: corsHeaders });
    }
  }
};

async function checkRateLimit(env, request, endpointType) {
  const clientIp = request.headers.get("CF-Connecting-IP") || request.headers.get("X-Forwarded-For") || "unknown";
  const now = Date.now();

  let windowMs = 60000; // 1 minute
  let maxRequests = 120; // default general API limit

  if (endpointType === "auth") {
    windowMs = 15 * 60 * 1000; // 15 minutes
    maxRequests = 5; // 5 attempts per 15 min for password reset / auth
  } else if (endpointType === "backup" || endpointType === "sync") {
    windowMs = 60 * 1000; // 1 minute
    maxRequests = 30; // 30 syncs per min
  }

  const windowKey = `${endpointType}:${clientIp}`;
  const windowStart = now - (now % windowMs);

  try {
    await env.DB.prepare(`
      CREATE TABLE IF NOT EXISTS transaction_counters (
        prefix TEXT PRIMARY KEY,
        current_number INTEGER NOT NULL DEFAULT 0
      )
    `).run();

    await env.DB.prepare(`
      CREATE TABLE IF NOT EXISTS notification_logs (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        deduplication_key TEXT NOT NULL UNIQUE,
        timestamp INTEGER NOT NULL DEFAULT (unixepoch() * 1000)
      )
    `).run();

    await env.DB.prepare(`
      CREATE TABLE IF NOT EXISTS shared_items (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        title TEXT NOT NULL,
        description TEXT DEFAULT '',
        created_at INTEGER NOT NULL DEFAULT (unixepoch() * 1000)
      )
    `).run();

    await env.DB.prepare(`
      CREATE TABLE IF NOT EXISTS rate_limits (
        key TEXT PRIMARY KEY,
        count INTEGER,
        window_start INTEGER
      )
    `).run();

    const record = await env.DB.prepare("SELECT count, window_start FROM rate_limits WHERE key = ?").bind(windowKey).first();

    if (!record || record.window_start !== windowStart) {
      await env.DB.prepare("INSERT OR REPLACE INTO rate_limits (key, count, window_start) VALUES (?, 1, ?)")
        .bind(windowKey, windowStart)
        .run();
      return true;
    }

    if (record.count >= maxRequests) {
      return false; // Rate limit exceeded (HTTP 429)
    }

    await env.DB.prepare("UPDATE rate_limits SET count = count + 1 WHERE key = ? AND window_start = ?").bind(windowKey, windowStart).run();
    return true;
  } catch (e) {
    return true; // Fail open gracefully
  }
}

async function getFirebaseResetLink(email, clientEmail, privateKeyPem) {
  try {
    function b64url(str) {
      return btoa(str).replace(/=/g, '').replace(/\+/g, '-').replace(/\//g, '_');
    }

    const now = Math.floor(Date.now() / 1000);
    const header = { alg: "RS256", typ: "JWT" };
    const payload = {
      iss: clientEmail,
      scope: "https://www.googleapis.com/auth/identitytoolkit https://www.googleapis.com/auth/cloud-platform",
      aud: "https://oauth2.googleapis.com/token",
      exp: now + 3600,
      iat: now
    };

    const encodedHeader = b64url(JSON.stringify(header));
    const encodedPayload = b64url(JSON.stringify(payload));
    const unsignedToken = `${encodedHeader}.${encodedPayload}`;

    const pemHeader = "-----BEGIN PRIVATE KEY-----";
    const pemFooter = "-----END PRIVATE KEY-----";
    let pemContents = privateKeyPem.replace(pemHeader, "").replace(pemFooter, "").replace(/\s/g, "");
    const binaryDer = Uint8Array.from(atob(pemContents), c => c.charCodeAt(0));

    const key = await crypto.subtle.importKey(
      "pkcs8",
      binaryDer.buffer,
      { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
      false,
      ["sign"]
    );

    const signature = await crypto.subtle.sign(
      "RSASSA-PKCS1-v1_5",
      key,
      new TextEncoder().encode(unsignedToken)
    );

    const encodedSignature = b64url(String.fromCharCode(...new Uint8Array(signature)));
    const jwt = `${unsignedToken}.${encodedSignature}`;

    const tokenRes = await fetch("https://oauth2.googleapis.com/token", {
      method: "POST",
      headers: { "Content-Type": "application/x-www-form-urlencoded" },
      body: `grant_type=urn%3Aietf%3Aparams%3Aoauth%3Agrant-type%3Ajwt-bearer&assertion=${jwt}`
    });

    const tokenData = await tokenRes.json();
    if (!tokenData.access_token) return null;

    const resetRes = await fetch("https://identitytoolkit.googleapis.com/v1/accounts:sendOobConfirmationCode?key=AIzaSyDGC60fdSEtRDxWUij90xOPrtefU9D08eU", {
      method: "POST",
      headers: {
        "Authorization": `Bearer ${tokenData.access_token}`,
        "Content-Type": "application/json"
      },
      body: JSON.stringify({
        requestType: "PASSWORD_RESET",
        email: email,
        continueUrl: "https://aps-stock.firebaseapp.com/__/auth/action"
      })
    });

    const resetData = await resetRes.json();
    return resetData.oobLink || null;
  } catch (e) {
    return null;
  }
}

async function ensureTables(env) {
  try {
    await env.DB.prepare(`
      CREATE TABLE IF NOT EXISTS users (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        uid TEXT UNIQUE NOT NULL,
        username TEXT UNIQUE NOT NULL,
        email TEXT UNIQUE,
        full_name TEXT NOT NULL,
        mobile_number TEXT,
        password_hash TEXT NOT NULL,
        role TEXT NOT NULL DEFAULT 'STAFF',
        assigned_permissions TEXT,
        is_active INTEGER NOT NULL DEFAULT 1,
        created_at INTEGER NOT NULL DEFAULT (unixepoch() * 1000),
        last_login INTEGER
      )
    `).run();

    await env.DB.prepare(`
      CREATE TABLE IF NOT EXISTS categories (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        name TEXT NOT NULL UNIQUE,
        description TEXT DEFAULT '',
        is_active INTEGER NOT NULL DEFAULT 1
      )
    `).run();

    await env.DB.prepare(`
      CREATE TABLE IF NOT EXISTS brands (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        name TEXT NOT NULL UNIQUE,
        is_active INTEGER NOT NULL DEFAULT 1
      )
    `).run();

    await env.DB.prepare(`
      CREATE TABLE IF NOT EXISTS units (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        name TEXT NOT NULL UNIQUE,
        symbol TEXT NOT NULL UNIQUE,
        is_active INTEGER NOT NULL DEFAULT 1
      )
    `).run();

    await env.DB.prepare(`
      CREATE TABLE IF NOT EXISTS items (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        code TEXT NOT NULL,
        name TEXT NOT NULL,
        category_id INTEGER NOT NULL,
        brand_id INTEGER,
        unit_id INTEGER NOT NULL,
        gsm INTEGER NOT NULL DEFAULT 0,
        size TEXT DEFAULT '',
        shop_stock INTEGER NOT NULL DEFAULT 0,
        godown_stock INTEGER NOT NULL DEFAULT 0,
        minimum_stock INTEGER NOT NULL DEFAULT 10,
        is_active INTEGER NOT NULL DEFAULT 1,
        created_at INTEGER NOT NULL DEFAULT (unixepoch() * 1000),
        updated_at INTEGER NOT NULL DEFAULT (unixepoch() * 1000)
      )
    `).run();

    await env.DB.prepare(`
      CREATE TABLE IF NOT EXISTS transactions (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        transaction_code TEXT NOT NULL UNIQUE,
        client_request_id TEXT NOT NULL UNIQUE,
        timestamp INTEGER NOT NULL DEFAULT (unixepoch() * 1000),
        item_id INTEGER NOT NULL,
        item_code TEXT NOT NULL,
        item_name TEXT NOT NULL,
        transaction_type TEXT NOT NULL,
        sale_type TEXT,
        location TEXT,
        source_location TEXT,
        destination_location TEXT,
        quantity INTEGER NOT NULL,
        shop_stock_before INTEGER NOT NULL,
        shop_stock_after INTEGER NOT NULL,
        godown_stock_before INTEGER NOT NULL,
        godown_stock_after INTEGER NOT NULL,
        user_id INTEGER NOT NULL,
        username TEXT NOT NULL,
        user_role TEXT NOT NULL,
        remarks TEXT DEFAULT '',
        reference_id TEXT,
        is_reversed INTEGER NOT NULL DEFAULT 0,
        reversed_transaction_id INTEGER
      )
    `).run();

    await env.DB.prepare(`
      CREATE TABLE IF NOT EXISTS adjustments (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        transaction_no TEXT NOT NULL UNIQUE,
        client_request_id TEXT NOT NULL UNIQUE,
        item_id INTEGER NOT NULL,
        location_id TEXT,
        adjustment_type TEXT NOT NULL,
        quantity INTEGER NOT NULL,
        previous_stock INTEGER NOT NULL,
        new_stock INTEGER NOT NULL,
        reason TEXT DEFAULT '',
        created_by TEXT NOT NULL,
        created_at INTEGER NOT NULL DEFAULT (unixepoch() * 1000),
        updated_at INTEGER NOT NULL DEFAULT (unixepoch() * 1000)
      )
    `).run();

    await env.DB.prepare(`
      CREATE TABLE IF NOT EXISTS inward_transactions (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        transaction_no TEXT NOT NULL UNIQUE,
        client_request_id TEXT NOT NULL UNIQUE,
        item_id INTEGER NOT NULL,
        location_id TEXT,
        quantity INTEGER NOT NULL,
        supplier_name TEXT,
        unit_price REAL,
        total_amount REAL,
        remarks TEXT DEFAULT '',
        created_by TEXT NOT NULL,
        created_at INTEGER NOT NULL DEFAULT (unixepoch() * 1000),
        updated_at INTEGER NOT NULL DEFAULT (unixepoch() * 1000)
      )
    `).run();

    await env.DB.prepare(`
      CREATE TABLE IF NOT EXISTS outward_transactions (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        transaction_no TEXT NOT NULL UNIQUE,
        client_request_id TEXT NOT NULL UNIQUE,
        item_id INTEGER NOT NULL,
        location_id TEXT,
        quantity INTEGER NOT NULL,
        recipient_name TEXT,
        remarks TEXT DEFAULT '',
        created_by TEXT NOT NULL,
        created_at INTEGER NOT NULL DEFAULT (unixepoch() * 1000),
        updated_at INTEGER NOT NULL DEFAULT (unixepoch() * 1000)
      )
    `).run();

    await env.DB.prepare(`
      CREATE TABLE IF NOT EXISTS return_transactions (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        transaction_no TEXT NOT NULL UNIQUE,
        client_request_id TEXT NOT NULL UNIQUE,
        item_id INTEGER NOT NULL,
        location_id TEXT,
        quantity INTEGER NOT NULL,
        reason TEXT DEFAULT '',
        created_by TEXT NOT NULL,
        created_at INTEGER NOT NULL DEFAULT (unixepoch() * 1000),
        updated_at INTEGER NOT NULL DEFAULT (unixepoch() * 1000)
      )
    `).run();

    await env.DB.prepare(`
      CREATE TABLE IF NOT EXISTS receipt_transactions (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        transaction_no TEXT NOT NULL UNIQUE,
        client_request_id TEXT NOT NULL UNIQUE,
        item_id INTEGER NOT NULL,
        location_id TEXT,
        quantity INTEGER NOT NULL,
        amount_received REAL,
        remarks TEXT DEFAULT '',
        created_by TEXT NOT NULL,
        created_at INTEGER NOT NULL DEFAULT (unixepoch() * 1000),
        updated_at INTEGER NOT NULL DEFAULT (unixepoch() * 1000)
      )
    `).run();

    await env.DB.prepare(`
      CREATE TABLE IF NOT EXISTS sales_transactions (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        transaction_no TEXT NOT NULL UNIQUE,
        client_request_id TEXT NOT NULL UNIQUE,
        item_id INTEGER NOT NULL,
        location_id TEXT,
        quantity INTEGER NOT NULL,
        unit_price REAL,
        total_amount REAL,
        customer_name TEXT,
        created_by TEXT NOT NULL,
        created_at INTEGER NOT NULL DEFAULT (unixepoch() * 1000),
        updated_at INTEGER NOT NULL DEFAULT (unixepoch() * 1000)
      )
    `).run();

    await env.DB.prepare(`
      CREATE TABLE IF NOT EXISTS transfer_transactions (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        transaction_no TEXT NOT NULL UNIQUE,
        client_request_id TEXT NOT NULL UNIQUE,
        item_id INTEGER NOT NULL,
        from_location_id TEXT,
        to_location_id TEXT,
        quantity INTEGER NOT NULL,
        created_by TEXT NOT NULL,
        created_at INTEGER NOT NULL DEFAULT (unixepoch() * 1000),
        updated_at INTEGER NOT NULL DEFAULT (unixepoch() * 1000)
      )
    `).run();

    await env.DB.prepare(`
      CREATE TABLE IF NOT EXISTS transaction_counters (
        prefix TEXT PRIMARY KEY,
        current_number INTEGER NOT NULL DEFAULT 0
      )
    `).run();

    // Initialize default counters if empty
    for (const prefix of ["AD", "IN", "OS", "RT", "RV", "SL", "TR"]) {
      await env.DB.prepare(`INSERT OR IGNORE INTO transaction_counters (prefix, current_number) VALUES (?, 0)`).bind(prefix).run();
    }

    await env.DB.prepare(`
      CREATE TABLE IF NOT EXISTS notification_logs (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        deduplication_key TEXT NOT NULL UNIQUE,
        timestamp INTEGER NOT NULL DEFAULT (unixepoch() * 1000)
      )
    `).run();

    await env.DB.prepare(`
      CREATE TABLE IF NOT EXISTS shared_items (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        title TEXT NOT NULL,
        description TEXT DEFAULT '',
        created_at INTEGER NOT NULL DEFAULT (unixepoch() * 1000)
      )
    `).run();

    await env.DB.prepare(`
      CREATE TABLE IF NOT EXISTS rate_limits (
        key TEXT PRIMARY KEY,
        count INTEGER,
        window_start INTEGER
      )
    `).run();

    // Run migration & reconciliation from old transactions table
    await migrateAndReconcileTransactions(env);
  } catch (e) {
    // Non-fatal if schema already exists or db init takes time
  }
}

async function migrateAndReconcileTransactions(env) {
  try {
    const tableCheck = await env.DB.prepare("SELECT name FROM sqlite_master WHERE type='table' AND name='transactions'").first();
    if (!tableCheck) return { status: "NO_OLD_TRANSACTIONS_TABLE" };

    const { results: oldTxns } = await env.DB.prepare("SELECT * FROM transactions").all();
    if (!oldTxns || oldTxns.length === 0) return { status: "EMPTY_OLD_TRANSACTIONS" };

    for (const txn of oldTxns) {
      const id = txn.id;
      const code = txn.transaction_code || "";
      const reqId = txn.client_request_id || "";
      const type = (txn.transaction_type || "").toUpperCase();
      const itemId = txn.item_id;

      let prefix = type.substring(0, 2);
      if (type.includes("ADJUST") || prefix === "AD") prefix = "AD";
      else if (type.includes("INWARD") || prefix === "IN") prefix = "IN";
      else if (type.includes("OUTWARD") || prefix === "OS") prefix = "OS";
      else if (type.includes("RETURN") || prefix === "RT") prefix = "RT";
      else if (type.includes("RECEIPT") || prefix === "RV") prefix = "RV";
      else if (type.includes("SALE") || prefix === "SL") prefix = "SL";
      else if (type.includes("TRANSFER") || prefix === "TR") prefix = "TR";
      else prefix = code.substring(0, 2);

      if (prefix === "AD") {
        await env.DB.prepare(`INSERT OR IGNORE INTO adjustments (id, transaction_no, client_request_id, item_id, location_id, adjustment_type, quantity, previous_stock, new_stock, reason, created_by, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`)
          .bind(txn.id, code, reqId, itemId, txn.location || "shop", "ADJUSTMENT", txn.quantity, txn.shop_stock_before, txn.shop_stock_after, txn.remarks || "", txn.username || "admin", txn.timestamp, txn.timestamp).run();
      } else if (prefix === "IN") {
        await env.DB.prepare(`INSERT OR IGNORE INTO inward_transactions (id, transaction_no, client_request_id, item_id, location_id, quantity, remarks, created_by, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`)
          .bind(txn.id, code, reqId, itemId, txn.location || "godown", txn.quantity, txn.remarks || "", txn.username || "admin", txn.timestamp, txn.timestamp).run();
      } else if (prefix === "OS") {
        await env.DB.prepare(`INSERT OR IGNORE INTO outward_transactions (id, transaction_no, client_request_id, item_id, location_id, quantity, remarks, created_by, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`)
          .bind(txn.id, code, reqId, itemId, txn.location || "shop", txn.quantity, txn.remarks || "", txn.username || "admin", txn.timestamp, txn.timestamp).run();
      } else if (prefix === "RT") {
        await env.DB.prepare(`INSERT OR IGNORE INTO return_transactions (id, transaction_no, client_request_id, item_id, location_id, quantity, reason, created_by, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`)
          .bind(txn.id, code, reqId, itemId, txn.location || "shop", txn.quantity, txn.remarks || "", txn.username || "admin", txn.timestamp, txn.timestamp).run();
      } else if (prefix === "RV") {
        await env.DB.prepare(`INSERT OR IGNORE INTO receipt_transactions (id, transaction_no, client_request_id, item_id, location_id, quantity, remarks, created_by, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`)
          .bind(txn.id, code, reqId, itemId, txn.location || "shop", txn.quantity, txn.remarks || "", txn.username || "admin", txn.timestamp, txn.timestamp).run();
      } else if (prefix === "SL") {
        await env.DB.prepare(`INSERT OR IGNORE INTO sales_transactions (id, transaction_no, client_request_id, item_id, location_id, quantity, total_amount, created_by, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`)
          .bind(txn.id, code, reqId, itemId, txn.location || "shop", txn.quantity, 0.0, txn.username || "admin", txn.timestamp, txn.timestamp).run();
      } else if (prefix === "TR") {
        await env.DB.prepare(`INSERT OR IGNORE INTO transfer_transactions (id, transaction_no, client_request_id, item_id, from_location_id, to_location_id, quantity, created_by, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`)
          .bind(txn.id, code, reqId, itemId, txn.source_location || "godown", txn.destination_location || "shop", txn.quantity, txn.username || "admin", txn.timestamp, txn.timestamp).run();
      }
    }
    return { status: "SUCCESS" };
  } catch (e) {
    return { status: "ERROR", error: e.message };
  }
}
