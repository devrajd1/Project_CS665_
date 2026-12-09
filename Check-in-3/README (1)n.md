# PriceDrop Diary: An Offline Price Tracker with a Smart Buy-Now Signal

**Project Check-in 3: ORM Integration, Front-End Validation, Testing, and Abstraction Roadblocks**

| Detail | Information |
|--------|-------------|
| Course | Introduction to Database Systems, Fall 2026 |
| Student | Dev Raj Dhungana |
| WSU ID | N348Z294 |
| Check-in | Check-in 3: High-Level Integration & Demonstration |
| Platform | Android mobile application |
| Stack | Kotlin, Jetpack Compose, Room (ORM), SQLite |
| Demo video | [https://youtu.be/uVECyI98c48](https://youtu.be/7KPWS2JjaWE) |

---

## 1. Problem Definition and Mobile Scope

### Problem

Prices for the same product change from store to store and from week to week. Without a record, it is hard to tell whether the price in front of me is a real deal or just looks like one.

PriceDrop Diary lets me log the prices I see and keeps the full history for each product. It calculates the lowest and average price, and it raises a buy-now signal when the latest price is genuinely good.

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

The design is in third normal form (3NF) with four tables. The Room entities use the same table and column names as the SQL schema.

| Table | Purpose | Key facts |
|-------|---------|-----------|
| Category | Groups products | Primary key `category_id`; `category_name` is unique |
| Product | One row per tracked item | Primary key `product_id`; columns `product_name`, `category_id` (foreign key), `target_price` (optional) |
| Store | Where a price was seen | Primary key `store_id`; `store_name` is unique in the database, and the app also blocks duplicates that differ only in case |
| PriceObservation | One price seen at a store on a date | Primary key `obs_id`; foreign keys to Product and Store; unique on (product, store, date) |

### Relationships and Delete Rules

| Relationship | Type | On delete |
|--------------|------|-----------|
| Category → Product | One-to-many | SET NULL: products are kept and shown as "Uncategorized" |
| Product → PriceObservation | One-to-many | CASCADE: deleting a product deletes its prices |
| Store → PriceObservation | One-to-many | CASCADE: the app warns how many prices will go before deleting |

<img width="2149" height="856" alt="ER_Diagram" src="https://github.com/user-attachments/assets/654dd200-849f-4ff0-abcb-56c8e61752e7" />


### Values That Are Calculated, Never Stored

The lowest price, average price, number of prices and the buy-now signal are computed by SQL every time they are shown. Nothing derived is saved, so no stored value can go out of date.

### Sample Data Loaded on First Launch

| Product | Category | Target | Prices |
|---------|----------|--------|--------|
| Noise-Cancelling Headphones | Electronics | $250.00 | 3: Amazon $299.99 (2026-09-01), Best Buy $279.99 (2026-09-15), Amazon $249.99 (2026-10-01). Lowest $249.99, average $276.66 |
| Running Shoes | Apparel | $90.00 | 3: Target $110.00 (2026-09-10), Target $89.99 (2026-10-02), Amazon $95.00 (2026-10-02). Lowest $89.99, average $98.33 |
| Espresso Grinder | Kitchen | none | No prices yet |

In total: 3 categories (Electronics, Apparel, Kitchen), 3 products, 3 stores (Amazon, Best Buy, Target) and 6 prices.

For the demo, I also added data through the app itself: the categories Fitness and Home Office, the stores Walmart, Costco and eBay, and the products Samsung TV, Smart Watch, Standing Desk, Yoga Mat and Air Fryer. None of this needed a schema change; it is just new rows.

### Example Queries

These are the kinds of SQL statements Room runs. Room checks the hand-written ones when the project builds.

**Filter the product list by category (simplified):**

```sql
SELECT * FROM Product WHERE category_id = 1;
```

**Supports:** the category chips on the main screen. **Result (sample data):** Noise-Cancelling Headphones. The app's real query uses `WHERE (:categoryId IS NULL OR p.category_id = :categoryId)`, so the "All" chip uses the same query.

**Count the prices stored for one product (used while testing the roadblock):**

```sql
SELECT COUNT(*) FROM PriceObservation WHERE product_id = 2;
```

**Count prices by product name** (Standing Desk is one of the products I added through the app):

```sql
SELECT COUNT(*)
FROM PriceObservation o
JOIN Product p ON p.product_id = o.product_id
WHERE p.product_name = 'Standing Desk';
```

The full statements for history, stats and the buy signal are in `data/dao/Daos.kt`; the buy signal is the `BUY_SIGNAL_SELECT` query.

---

## 3. The Smart Buy-Now Rule

Only the latest price at each store is considered. A product becomes a deal when either condition is true:

| Rule | Condition |
|------|-----------|
| Target hit | The latest price is at or below the product's target price |
| Historical deal | The product has at least 3 prices, and the latest price is within 5% of the lowest price (price ≤ 1.05 × lowest) and below the average |

With the sample data, this gives exactly two deals: Headphones at Amazon for $249.99 and Running Shoes at Target for $89.99. Best Buy at $279.99 is above the average, so it doesn't count.

Deals appear as green **BUY NOW** cards on the main screen and on the bell screen. When a newly logged price qualifies, a phone notification is also posted.

---

## 4. ORM Integration

| Layer | File | Role |
|-------|------|------|
| Entities | `data/entity/Entities.kt` | Maps each table to a Kotlin class, including foreign keys and the unique index |
| DAOs | `data/dao/Daos.kt` | Holds the SQL queries and the insert, update and delete methods |
| Database | `data/PriceDropDatabase.kt` | Creates the database, loads the sample data, adds integrity triggers and logs SQL in debug builds |
| Repository | `data/PriceDropRepository.kt` | Sits between the screens and the DAOs; checks duplicates and turns SQLite errors into readable messages |
| Validators | `domain/Validators.kt` | Checks every input before it reaches the repository |

### How the App Talks to the Database

```mermaid
flowchart LR
    A["Screens: Product List /<br/>Detail / Log Price /<br/>Stores / Signals"] --> B["Validators<br/>(front-end checks)"]
    B --> C["PriceDropRepository<br/>(duplicate checks)"]
    C --> D["DAOs<br/>(Room ORM)"]
    D --> E[("SQLite:<br/>Category,<br/>Product,<br/>Store,<br/>PriceObservation")]
```

When I save a price:

1. The screen passes my input to its ViewModel.
2. The ViewModel runs every field through `Validators`. If anything is wrong, a red message appears and no SQL runs.
3. The repository checks for an existing price for that product, store and date.
4. The DAO inserts the row and, in the same transaction, runs the buy-signal query for that product.
5. If the new price is a deal, a local notification is posted.
6. Room notices that `PriceObservation` changed and re-runs the queries watching it. Through Kotlin `Flow`, the history, stats card, product list and bell badge all update by themselves.

### Entity Example

Table and column names are set explicitly, so the database Room creates matches the SQL schema:

```kotlin
@Entity(
    tableName = "PriceObservation",
    foreignKeys = [
        ForeignKey(entity = Product::class, parentColumns = ["product_id"],
                   childColumns = ["product_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = Store::class, parentColumns = ["store_id"],
                   childColumns = ["store_id"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index(value = ["product_id", "store_id", "observed_date"], unique = true)]
)
data class PriceObservation(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "obs_id") val obsId: Long = 0,
    @ColumnInfo(name = "product_id") val productId: Long,
    @ColumnInfo(name = "store_id") val storeId: Long,
    @ColumnInfo(name = "price") val price: Double,
    @ColumnInfo(name = "observed_date") val observedDate: String,
    @ColumnInfo(name = "note") val note: String?
)
```

Room cannot express SQL CHECK constraints in its annotations, so the original CHECK rules are restored as database triggers in `INTEGRITY_TRIGGERS` (see Section 7.3).

All writes use ABORT on conflict, and none use REPLACE. The reason is explained in Section 7.2.

---

## 5. Front-End Validation

Bad input is stopped in three places.

| Layer | What it does |
|-------|--------------|
| Screens and Validators | Show a red message under the field and block the save |
| Repository | Rejects a duplicate before it hits the database and explains why; catches any SQLite constraint error so the app never crashes |
| Database | Unique indexes and triggers reject bad rows as a last backup |

| Input | Rule |
|-------|------|
| Product name | Required (at most 100 characters) |
| Target price | Optional; if given, greater than 0 with at most 2 decimals (so 12.345 and -5 are rejected) |
| Price | A valid number greater than 0 with at most 2 decimals (abc is rejected) |
| Store | Must be chosen |
| Date | A real calendar date (2026-02-30 is rejected) and not in the future |
| Store name | Required and unique ignoring case (best buy is rejected if "Best Buy" exists); the app checks this before the insert |
| Price per day | Only one price per product, store and date; the app explains the conflict |

### Handling Data Securely and Gracefully

- **No SQL injection:** Room binds every value as a `?` parameter, so typed input never becomes part of the SQL text.
- **Private and offline:** the database is stored in the app's private storage, and the app does not request internet access.
- **No silent overwrites:** every write uses ABORT, so a conflict becomes a message instead of a hidden replacement.
- **Safe deletes:** every delete asks for confirmation and says what will cascade.
- **No double saves:** the Save button is disabled while a save is running.

---

## 6. Testing

| Test set | Count | Location |
|----------|-------|----------|
| Validation unit tests | 24 | `app/src/test/.../domain/ValidatorsTest.kt` |
| Database tests | 13 | `app/src/androidTest/.../data/PriceDropDatabaseTest.kt` |
| UI tests | 8 | `app/src/androidTest/.../ui/PriceDropUiTest.kt` |

The database and UI tests need the emulator running. They reset the app's data back to the sample data when they run.

### Test Results

<img width="1907" height="782" alt="Test results" src="https://github.com/user-attachments/assets/ad3d4f2d-0089-4d05-9a9c-8ca9c2d2c110" />
<img width="1877" height="692" alt="DataBase Test" src="https://github.com/user-attachments/assets/ed198b4c-69bb-4a79-82eb-5271752e25d9" />
<img width="1902" height="640" alt="UI Test" src="https://github.com/user-attachments/assets/fe065a1a-0042-4335-a633-74652b78a933" />



### Manual Test Cases

These test cases guide the demo video. TC-06 is shown after TC-10, so that the steps that delete data come last.

| ID | What it checks | Steps | Expected result | Result |
|----|----------------|-------|-----------------|--------|
| TC-01 | First launch | Open the app | Sample products appear; deals show BUY NOW | Pass |
| TC-02 | Category filter | Tap Electronics, then All | Only products of the chosen category show | Pass |
| TC-03 | Price history | Open Headphones | Prices listed newest first with store names | Pass |
| TC-04 | Stats card | Same screen | Lowest $249.99, average $276.66, 3 prices for the Headphones | Pass |
| TC-05 | Buy-now screen | Tap the bell | Only products with a current deal are listed | Pass |
| TC-06 | Historical deal | Smart Watch (no target): log eBay $220.00, $210.00, then $199.00 | After the third price, a notification appears | Pass |
| TC-07 | Product validation | Save with an empty name, then target 12.345, then -5 | Empty name, 12.345 and -5 are rejected | Pass |
| TC-08 | Add and edit a product | Save Air Fryer ($79.99); edit the Headphones target to 240 | New product saved; editing the target keeps all prices | Pass |
| TC-09 | Price validation | Enter abc, 2026-02-30, then a future date | abc, 2026-02-30 and a future date are rejected | Pass |
| TC-10 | One price per day | Running Shoes, Target, $85.00, 2026-10-02 | The duplicate day is refused with a message | Pass |
| TC-11 | Delete a store | Delete Amazon | Cascade warning; that store's prices are removed | Pass |
| TC-12 | Delete a category, duplicate store | Delete Electronics; add "best buy" | Products become "Uncategorized"; duplicate store name rejected | Pass |

---

## 7. Overcoming Abstraction Roadblocks

### 7.1 The Database Inspector Rewrote My Query

To get underneath Room, I used Android Studio's Database Inspector to run SQL directly on the app's database. My first query failed with:

```
near ";": syntax error (code 1 SQLITE_ERROR) while compiling:
SELECT * FROM (SELECT product_id, product_name, target_price FROM Product; ) LIMIT 0, 1
```

The error message showed what was really going on. The inspector doesn't run my text as typed: it wraps it inside another query so it can page the results, and a semicolon inside those brackets is invalid. My query was fine; the tool around it changed it. After I removed the semicolons, every statement ran, which is why the statements below have none.

### 7.2 REPLACE and CASCADE: A "Save" That Deletes Data

**The risk.** Room's one-line upsert, `@Insert(onConflict = REPLACE)`, is a common shortcut for saving both new and edited rows. During development, it was flagged to me as dangerous for my schema (see Section 9), so I tested it myself below the ORM instead of just accepting that.

**Why it's dangerous.** SQLite runs INSERT OR REPLACE as a DELETE followed by an INSERT. Room turns foreign keys on, so that hidden delete fires the ON DELETE CASCADE rule on PriceObservation, and every price for that product is removed. No error is shown.

**How I verified it.** I ran the statement Room generates for that upsert directly in the Database Inspector and counted Running Shoes' prices before and after:

```sql
SELECT COUNT(*) FROM PriceObservation WHERE product_id = 2
```
<img width="1825" height="353" alt="image" src="https://github.com/user-attachments/assets/03b8cbf8-c79b-4bf9-8076-595c9ab879a3" />


```sql
INSERT OR REPLACE INTO Product (product_id, product_name, category_id, target_price) VALUES (2, 'Running Shoes', 2, 85.00)
SELECT COUNT(*) FROM PriceObservation WHERE product_id = 2
```
<img width="1877" height="367" alt="image" src="https://github.com/user-attachments/assets/6aee0767-ad3c-4ff1-9cc2-5d8e2a36c8ec" />


The count went from 2 to 0, and when I opened Running Shoes in the app, it showed no prices.
<img width="1870" height="481" alt="image" src="https://github.com/user-attachments/assets/9c4c56cd-4c9b-4913-aefe-4c381539bcce" />

Then I confirmed that a real UPDATE keeps the history:

```sql
UPDATE Product SET target_price = 320 WHERE product_name = 'Standing Desk'
```


The count for Standing Desk stayed at 3.

### 7.3 Room Silently Dropped the CHECK Constraints

When I compared Room's exported schema (`app/schemas/.../1.json`) with my SQL schema, all of the CHECK constraints were missing. Room has no annotation for them and gives no warning. They are now restored as BEFORE INSERT and BEFORE UPDATE triggers, so the database still rejects a price of 0 or less and impossible dates like 2026-02-30, even if the screens are bypassed.

### Fix

- Edits use `@Update`, which changes the row in place, and every write uses ABORT.
- One regression test reproduces the REPLACE behavior, and another proves that updating keeps the history.
- Database tests insert invalid rows directly to prove the triggers reject them.
- The old upsert stays in `Daos.kt` as `upsertLegacyDoNotUse`, for the test only; the app never calls it.

---

## 8. How to Build and Run

1. Install Android Studio and open the `PriceDropDiary` folder (the one containing `settings.gradle.kts`).
2. Wait for the Gradle sync to finish. The first sync takes several minutes.
3. If sync fails with "Incompatible Gradle JVM version", set **Settings → Build, Execution, Deployment → Build Tools → Gradle → Gradle JDK** to JDK 21 (or 17) and sync again.
4. Create a Pixel 7 emulator (API 34 or 35) in Device Manager.
5. Press the green Run button and allow notifications when asked.
6. Run the tests from the Project panel. Right-click `ValidatorsTest` for the unit tests, or right-click the androidTest package with the emulator running for the rest.

To keep the repository small, the build folders (`.gradle`, `.idea`, `build`, `app/build`, `.kotlin`) and `local.properties` are not committed. Android Studio recreates them.

---

## 9. AI Utilization

### Purpose

Generative AI was used as a supplementary learning and problem-solving tool during the development of PriceDrop Diary. I was responsible for writing, implementing, integrating, and testing the application code. AI assistance was used to clarify technical concepts, understand errors, explore possible solutions, and troubleshoot development issues.

AI was used as a supporting resource rather than a replacement for my development work.

### Tool Used

- **AI Tool:** Claude 
- **Interface:** Claude Chat Interface
- **Purpose:** Technical guidance, debugging assistance, conceptual clarification, and problem-solving.

### What I Did

| Area | My Contribution |
|------|-----------------|
| Database design | Designed the 3NF database schema, including tables, primary keys, foreign keys, relationships, constraints, and sample data. |
| Application development | Wrote and implemented the Kotlin, Jetpack Compose, Room, DAO, repository, and validation code. |
| Database integration | Connected Room entities and DAOs to the SQLite database and application screens. |
| Business logic | Implemented price calculations, price history, and the buy-now decision logic. |
| Testing | Created and executed unit tests, database tests, UI tests, and manual test cases. |
| Debugging | Investigated application errors and verified solutions through Android Studio and Database Inspector. |
| Final verification | Ran the application, checked database behavior, verified test results, and recorded the demonstration. |

### AI Assistance and Prompt Log

The following log documents the types of questions used to obtain AI assistance, the responses received, and how the guidance affected the project. The prompts below are reconstructed summaries and should be replaced with the original prompts and responses where available.

#### Prompt 1: Understanding Room ORM Integration

**Prompt:**

> Explain how Room ORM works with SQLite in an Android application using Kotlin. Explain the relationship between entities, DAOs, the database class, and the repository layer. How do these components interact when inserting and retrieving records?

**AI Response Summary:**

AI explained the responsibilities of Room entities, DAOs, database configuration, and repository classes. It clarified how Room maps Kotlin objects to database tables and how DAO methods execute SQL queries.

**Outcome:**

I used this explanation to better understand the ORM architecture and organize the database integration. I implemented the corresponding application components myself.

#### Prompt 2: Troubleshooting Database Inspector SQL Errors

**Prompt:**

> Why does Android Studio Database Inspector sometimes return a syntax error when executing a SELECT query containing a semicolon? Explain how the Database Inspector processes SQL statements.

**AI Response Summary:**

AI suggested that Database Inspector may wrap queries internally to support result inspection and pagination. A trailing semicolon inside a wrapped query can cause a syntax error.

**Outcome:**

I investigated the issue in Database Inspector and removed the trailing semicolons from the queries. The queries then executed successfully.

#### Prompt 3: Understanding SQLite REPLACE and Foreign Key Cascades

**Prompt:**

> What happens when SQLite executes INSERT OR REPLACE on a parent table that has child records with ON DELETE CASCADE? Can this operation delete related records? Explain the difference between REPLACE and UPDATE.

**AI Response Summary:**

AI explained that SQLite REPLACE can delete the conflicting parent row before inserting its replacement. This can activate ON DELETE CASCADE and remove associated child records. UPDATE modifies an existing record without performing that replacement behavior.

**Outcome:**

I investigated this behavior directly using Database Inspector. I compared the number of price observations before and after REPLACE and verified that the associated records were deleted. I then tested UPDATE and confirmed that the existing price history remained intact. Based on these findings, I used UPDATE for editing existing records.

#### Prompt 4: Understanding Missing CHECK Constraints in Room

**Prompt:**

> Why might SQLite CHECK constraints defined in an original SQL schema be missing when using Room entities? What alternatives are available to enforce database-level validation?

**AI Response Summary:**

AI explained that Room annotations do not directly support every SQLite constraint, including CHECK constraints. It suggested using SQLite triggers as an alternative for enforcing certain database-level validation rules.

**Outcome:**

I compared the exported Room schema with my original SQL design, identified the missing constraints, and implemented database triggers to preserve the required validation behavior. I also tested the triggers by attempting to insert invalid values.

#### Prompt 5: Understanding Database Validation Layers

**Prompt:**

> How should input validation be handled in an Android application that uses Room and SQLite? Explain the responsibilities of the UI, validation layer, repository, and database.

**AI Response Summary:**

AI described how validation can be distributed across multiple layers. It explained that UI validation improves user feedback, repository validation handles application-level checks, and database constraints provide a final integrity safeguard.

**Outcome:**

I reviewed the validation structure of my application and used this guidance to understand the purpose of each validation layer. I verified the behavior using invalid input cases and database tests.

#### Prompt 6: Understanding Kotlin Flow and Automatic UI Updates

**Prompt:**

> How does Kotlin Flow work with Room DAO queries? Explain how database changes can automatically update the UI in a Jetpack Compose application.

**AI Response Summary:**

AI explained how Room can expose observable query results through Kotlin Flow and how collecting those results allows the application to react to database changes.

**Outcome:**

This helped me understand how changes to price observations can propagate to the product list, price history, statistics, and buy-now screen without manually refreshing every screen.

### Overall AI Contribution

AI was used as a technical reference and debugging assistant rather than as a replacement for my development work.

I wrote and implemented the application code, made the database and application design decisions, performed the testing, and verified the final behavior. AI responses were used to improve my understanding of technical issues and investigate potential solutions.

The final implementation decisions were made after reviewing and testing the behavior in my own development environment.

### References

- Claude (Anthropic), AI assistance used during development, December 2026. Prompt summaries, response summaries, and corresponding project outcomes are documented above.
- Android Developers, [Save data in a local database using Room](https://developer.android.com/training/data-storage/room).
- SQLite, [The ON CONFLICT clause](https://www.sqlite.org/lang_conflict.html).
- SQLite, [Foreign key support](https://www.sqlite.org/foreignkeys.html).

## 10. Limitations

- Single user on one device; no sync or backup.
- Prices are entered by hand, and logged prices can be deleted but not edited.
- The buy-now rule uses fixed thresholds (within 5% of the lowest price, at least 3 prices).
- The database and UI tests need an emulator or device and reset the app's data when they run.

---

## 11. Conclusion

PriceDrop Diary ended up as a working offline Android app. It tracks prices across stores, shows the lowest and average price, and tells me when a deal is actually worth buying. The 3NF schema stayed exactly the same; Room just connected it to the screens.

The most useful part for me was digging underneath the ORM. The Database Inspector quietly rewrote my queries. One innocent-looking REPLACE would have wiped a product's price history through a cascade rule I designed myself. And Room had silently dropped my CHECK constraints. All three are explained in Section 7, and the last two are fixed and tested. My takeaway: an ORM saves time, but you still have to check the SQL it runs.

---

## References

- Android Developers, *Save data in a local database using Room*: https://developer.android.com/training/data-storage/room
- SQLite, *The ON CONFLICT clause*: https://www.sqlite.org/lang_conflict.html
- SQLite, *Foreign key support*: https://www.sqlite.org/foreignkeys.html
- Claude (Anthropic): AI assistance as described in Section 9; full prompt log in the Check-in 3 report.
