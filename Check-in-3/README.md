# PriceDrop Diary: An Offline Price Tracker with a Smart Buy-Now Signal

**Project Check-in 3: ORM Integration, Front-End Validation, and Testing**

| Detail | Information |
|--------|-------------|
| Student | Dev Raj Dhungana |
| WSU ID | N348Z294 |
| Check-in | Check-in 3 |
| Platform | Android mobile application |
| Stack | Kotlin, Jetpack Compose, Room (ORM), SQLite |
| Demo video | https://youtu.be/uVECyI98c48 |

---

## 1. Problem Definition and Mobile Scope

### Problem

Prices for the same product change from store to store and from week to week. Without a record, it is hard to tell whether the price in front of me is a real deal or just looks like one.

PriceDrop Diary lets me log the prices I see, keeps the full history for each product, calculates the lowest and average price, and raises a buy-now signal when the latest price is genuinely good.

### Target Platform

Android mobile application.

**Platform constraints:** The app stores everything in a local, on-device SQLite database accessed through Room. It works offline for a single user, so there is no server and no login. A deal notification is a local Android notification.

### Scope

| In Scope | Out of Scope |
|----------|--------------|
| Products with categories and an optional target price | Cloud sync or multiple users |
| Stores, including an online/in-person flag | Scraping prices from websites |
| Logging one price per product, store and day | Price alerts pushed from a server |
| Price history, lowest price, average price and price count per product | Barcode scanning |
| Buy-now signal with a local phone notification | Charts and exports |
| Product list filtered by category | |

---

## 2. Database Design and Mechanics

### Tables, Primary Keys and Foreign Keys

The design is in third normal form (3NF) with four tables. Room entities use the same table and column names as the SQL schema.

| Table | Purpose | Key facts |
|-------|---------|-----------|
| Category | Groups products | Primary key `category_id` |
| Product | One row per tracked item | Primary key `product_id`; columns include `product_name`, `category_id`, `target_price` |
| Store | Where a price was seen | Primary key `store_id`; names are unique ignoring case |
| PriceObservation | One price seen at a store on a date | Foreign keys to Product and Store; unique on product, store and date |

### Relationships and Delete Rules

```mermaid
erDiagram
    Category ||--o{ Product : "groups"
    Product  ||--o{ PriceObservation : "has"
    Store    ||--o{ PriceObservation : "recorded at"
```

| Relationship | Type | On delete |
|--------------|------|-----------|
| Category → Product | One-to-many | `SET NULL`: products are kept and shown as "Uncategorized" |
| Product → PriceObservation | One-to-many | `CASCADE`: deleting a product deletes its prices |
| Store → PriceObservation | One-to-many | `CASCADE`: the app warns how many prices will go before deleting |

### Values That Are Calculated, Never Stored

The lowest price, average price, number of prices and the buy-now signal are computed by SQL every time they are shown. Nothing derived is saved, so no stored value can go out of date.

### Sample Data Loaded on First Launch

| Product | Prices | Notes |
|---------|--------|-------|
| Noise-Cancelling Headphones | 3 (Amazon $299.99, Best Buy $279.99, Amazon $249.99) | Target $250.00, lowest $249.99, average $276.66 |
| Running Shoes | 2 | Includes a Target price of $85.00 on 2026-10-02 |
| Espresso Grinder | 1 | |

In total: 3 products, 3 stores (Amazon, Best Buy, Target) and 6 prices.

### Example Queries

These are the kinds of SQL statements Room runs. Room checks the hand-written ones when the project builds.

**Filter the product list by category:**

```sql
SELECT * FROM Product WHERE category_id = 1;
```

**Supports:** the category chips on the main screen.

**Count the prices stored for one product** (used while debugging the roadblock):

```sql
SELECT COUNT(*) FROM PriceObservation WHERE product_id = 2;

```

**Count prices by product name:**

```sql
SELECT COUNT(*)
FROM PriceObservation o
JOIN Product p ON p.product_id = o.product_id
WHERE p.product_name = 'Standing Desk';
```



The full statements for history, stats and the buy signal are in `data/dao/Daos.kt` (the buy signal is the `BUY_SIGNAL_SELECT` query).

---

## 3. The Smart Buy-Now Rule

Only the **latest price at each store** is considered. A product becomes a deal when either condition is true:

| Rule | Condition |
|------|-----------|
| Target hit | The latest price is at or below the product's target price |
| Historical deal | The product has at least 3 prices, and the latest price is within 5% of the lowest price and below the average |

Deals appear as green BUY NOW cards on the main screen, on the bell screen, and as a phone notification when a newly logged price qualifies.

---

## 4. ORM Integration

| Layer | File | Role |
|-------|------|------|
| Entities | `data/entity/Entities.kt` | Maps each table to a Kotlin class, including foreign keys and the unique index |
| DAOs | `data/dao/Daos.kt` | Holds the SQL queries and the insert, update and delete methods |
| Database | `data/PriceDropDatabase.kt` | Creates the database, loads the sample data and adds integrity triggers |
| Repository | `data/PriceDropRepository.kt` | Sits between the screens and the DAOs |
| Validators | `domain/Validators.kt` | Checks every input before it reaches the repository |

Room cannot express SQL `CHECK` constraints in its annotations, so the original CHECK rules are restored as database triggers in `INTEGRITY_TRIGGERS`.

All writes use `ABORT` on conflict. None use `REPLACE`. The reason is in Section 7.

---

## 5. Front-End Validation

Bad input is stopped in three places.

| Layer | What it does |
|-------|--------------|
| Screens and Validators | Show a red message under the field and block the save |
| Repository | Rejects a duplicate before it hits the database and explains why |
| Database | Unique index and triggers reject bad rows as a last backup |

| Input | Rule |
|-------|------|
| Product name | Required |
| Target price | Optional; if given, greater than 0 with at most 2 decimals (so `12.345` and `-5` are rejected) |
| Price | A valid number greater than 0 with at most 2 decimals (`abc` is rejected) |
| Store | Must be chosen |
| Date | A real calendar date (`2026-02-30` is rejected) and not in the future |
| Store name | Required and unique ignoring case (`best buy` is rejected if "Best Buy" exists) |
| Price per day | Only one price per product, store and date; the app explains the conflict |

---

## 6. Testing

| Test set | Count | Location |
|----------|-------|----------|
| Validation unit tests | 24 | `app/src/test/.../domain/ValidatorsTest` |
| Database tests | 13 | `app/src/androidTest/.../data/PriceDropDatabaseTest` |
| UI tests | 8 | `app/src/androidTest/` |
<img width="1842" height="602" alt="Test results" src="https://github.com/user-attachments/assets/b2b91148-36fe-4eb1-9913-71c61edfc0c0" />


The database and UI tests need the emulator running. They reset the app's data back to the sample data when they run.

### Manual Test Cases

| ID | What it checks | Expected result |
|----|----------------|-----------------|
| TC-01 | First launch | Sample products appear; deals show BUY NOW |
| TC-02 | Category filter | Only products of the chosen category show |
| TC-03 | Price history | Prices listed newest first with store names |
| TC-04 | Stats card | Lowest $249.99, average $276.66, 3 prices for the Headphones |
| TC-05 | Buy-now screen | Only products with a current deal are listed |
| TC-06 | Historical deal | After the third price, a notification appears |
| TC-07 | Product validation | Empty name, `12.345` and `-5` are rejected |
| TC-08 | Add and edit a product | New product saved; editing the target keeps all prices |
| TC-09 | Price validation | `abc`, `2026-02-30` and a future date are rejected |
| TC-10 | One price per day | Duplicate day for the same product and store is refused with a message |
| TC-11 | Delete a store | Cascade warning; that store's prices are removed |
| TC-12 | Delete a category, duplicate store | Products become "Uncategorized"; duplicate store name rejected |

---

## 7. The Abstraction Roadblock: REPLACE and CASCADE

### What happened

An early version used Room's one-line upsert (`@Insert(onConflict = REPLACE)`) to save both new and edited products. Editing a product's target price made all of its prices disappear. There was no crash and no error message.

### Why

SQLite runs `INSERT OR REPLACE` as a `DELETE` followed by an `INSERT`. The delete triggered the `ON DELETE CASCADE` rule on PriceObservation, so every price for that product was removed.

### How it was found

1. Read the SQL Room actually runs through Logcat (filter: `tag:RoomSQL`).
2. Ran the same statement in Android Studio's **Database Inspector** and counted the prices before and after:

```sql
SELECT COUNT(*) FROM PriceObservation WHERE product_id = 2

```
<img width="1917" height="418" alt="image" src="https://github.com/user-attachments/assets/817990e1-1b8d-41b2-b881-9b2d0be1c5be" />

```sql
INSERT OR REPLACE INTO Product (product_id, product_name, category_id, target_price) VALUES (2, 'Running Shoes', 2, 85.00)
```

```sql
SELECT COUNT(*) FROM PriceObservation WHERE product_id = 2
```

The count went from 2 to 0.

3. Confirmed that a real `UPDATE` keeps the history:

```sql
UPDATE Product SET target_price = 320 WHERE product_name = 'Standing Desk'
```
<img width="317" height="396" alt="image" src="https://github.com/user-attachments/assets/398ec939-d0bb-4dbf-a45b-5e460fd752c1" />

The count for Standing Desk stayed at 3.

### A second small abstraction moment

The Database Inspector wraps each query inside another query, so a trailing semicolon causes an error. The statements above are written without semicolons for that reason.

### Fix

Edits now use `@Update`, which changes the row in place. Every write uses `ABORT`, and a regression test reproduces the REPLACE bug and another proves that updating keeps the history. The old method stays in `Daos.kt` as `upsertLegacyDoNotUse` for demonstration only.

---

## 8. How to Build and Run

1. Install Android Studio and open the `PriceDropDiary` folder (the one containing `settings.gradle.kts`).
2. Wait for the Gradle sync to finish (the first sync takes several minutes).
3. Create a Pixel 7 emulator (API 34 or 35) in Device Manager.
4. Press the green **Run** button and allow notifications when asked.
5. Run the tests from the Project panel: right-click `ValidatorsTest` for the unit tests, or the `androidTest` package with the emulator running for the rest.

To keep the repository small, build folders (`.gradle`, `.idea`, `build`, `app/build`, `.kotlin`) and `local.properties` are not committed. Android Studio recreates them.

---

## 9. AI Utilization

### Goal

This project used generative AI heavily, and this section states exactly how, so the use can be evaluated under the course AI policy.

### Tool

Claude (Anthropic), used through the Claude chat interface.

### What the AI did

| Area | AI contribution |
|------|-----------------|
| App code | Generated the Kotlin, Jetpack Compose and Room code, including the DAOs, repository and validators |
| Tests | Generated the 24 unit tests, 13 database tests and 8 UI tests |
| Concept explanations | Explained Room, validation layers and the REPLACE and CASCADE interaction |
| Documents | Drafted the report, this README, the test cases and the video script |
| Setup help | Gave click-by-click Android Studio instructions and fixed the Database Inspector semicolon issue |

### What I did

| Area | My contribution |
|------|-----------------|
| Database design | The 3NF schema this app is built on, with its constraints and sample data |
| Setup | Installed Android Studio, ran the Gradle sync, built the emulator and ran the app |
| Data | Added extra products, categories, stores and prices through the app |
| Verification | Ran the app, reproduced the roadblock in the Database Inspector and recorded the demo |


---

## 10. Limitations

- Single user on one device; no sync or backup.
- Prices are entered by hand.
- The buy-now rule uses fixed thresholds (5% of the lowest price, at least 3 prices).
- The database and UI tests need an emulator or device and reset the app's data when they run.

---

## 11.Conclusion

PriceDrop Diary ended up as a working offline Android app. It tracks prices across stores, shows the lowest and average price, and tells me when a deal is actually worth buying. The 3NF schema stayed exactly the same; Room just connected it to the screens.

The most useful part for me was digging underneath the ORM. One innocent-looking `REPLACE` was quietly wiping a product's price history through a cascade rule I'd designed myself, and Room had silently dropped my CHECK constraints. Both are fixed and tested now. My takeaway: an ORM saves time, but you still have to check the SQL it runs.



