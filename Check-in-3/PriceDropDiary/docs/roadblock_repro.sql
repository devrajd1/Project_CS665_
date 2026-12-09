-- Check-in 3 roadblock: reproduce the hidden data loss OUTSIDE Room, in plain SQLite.
-- Run:  sqlite3 :memory: < docs/roadblock_repro.sql
-- (uses the same 3NF schema and the same six observations as Check-in 1 and 2)

PRAGMA foreign_keys = ON;
.headers on
.mode column

CREATE TABLE Category (category_id INTEGER PRIMARY KEY, category_name TEXT NOT NULL UNIQUE);
CREATE TABLE Product (
  product_id INTEGER PRIMARY KEY, product_name TEXT NOT NULL, category_id INTEGER, target_price REAL,
  FOREIGN KEY (category_id) REFERENCES Category(category_id) ON DELETE SET NULL);
CREATE TABLE Store (store_id INTEGER PRIMARY KEY, store_name TEXT NOT NULL UNIQUE, is_online INTEGER NOT NULL DEFAULT 0);
CREATE TABLE PriceObservation (
  obs_id INTEGER PRIMARY KEY, product_id INTEGER NOT NULL, store_id INTEGER NOT NULL,
  price REAL NOT NULL, observed_date TEXT NOT NULL, note TEXT,
  FOREIGN KEY (product_id) REFERENCES Product(product_id) ON DELETE CASCADE,
  FOREIGN KEY (store_id) REFERENCES Store(store_id) ON DELETE CASCADE,
  UNIQUE (product_id, store_id, observed_date));

INSERT INTO Category VALUES (1,'Electronics'),(2,'Apparel'),(3,'Kitchen');
INSERT INTO Product VALUES (1,'Noise-Cancelling Headphones',1,250.00),(2,'Running Shoes',2,90.00),(3,'Espresso Grinder',3,NULL);
INSERT INTO Store VALUES (1,'Amazon',1),(2,'Best Buy',0),(3,'Target',0);
INSERT INTO PriceObservation VALUES
  (1,1,1,299.99,'2026-09-01',NULL),(2,1,2,279.99,'2026-09-15',NULL),(3,1,1,249.99,'2026-10-01',NULL),
  (4,2,3,110.00,'2026-09-10',NULL),(5,2,3,89.99,'2026-10-02',NULL),(6,2,1,95.00,'2026-10-02',NULL);

SELECT 'before edit' AS step, COUNT(*) AS headphone_prices FROM PriceObservation WHERE product_id = 1;

-- 1) What Room generated for @Insert(onConflict = OnConflictStrategy.REPLACE) (copied from the RoomSQL log)
INSERT OR REPLACE INTO Product (product_id, product_name, category_id, target_price)
VALUES (1, 'Noise-Cancelling Headphones', 1, 240.00);

SELECT 'after INSERT OR REPLACE' AS step, COUNT(*) AS headphone_prices FROM PriceObservation WHERE product_id = 1;
-- -> 0. No error was raised. REPLACE deleted product row 1 and re-inserted it, and the DELETE cascaded.

-- 2) Put the history back and try the fix: what @Update generates
INSERT INTO PriceObservation VALUES
  (1,1,1,299.99,'2026-09-01',NULL),(2,1,2,279.99,'2026-09-15',NULL),(3,1,1,249.99,'2026-10-01',NULL);
UPDATE Product SET product_name = 'Noise-Cancelling Headphones', category_id = 1, target_price = 240.00
WHERE product_id = 1;

SELECT 'after UPDATE' AS step, COUNT(*) AS headphone_prices FROM PriceObservation WHERE product_id = 1;
-- -> 3. The row is changed in place, nothing is deleted, nothing cascades.
