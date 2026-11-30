# QuickMartPOS

QuickMartPOS is a Java Swing point-of-sale application for a small grocery store. Cashiers can look up products by name or barcode, build a cart, take cash payments, and issue receipts. The app records sales, updates stock, and tracks cash drawer sessions in MySQL.

## Checkout

![QuickMartPOS cashier checkout with sample groceries in the cart and a cash payment ready to complete](assets/quickmart-checkout.svg)

*Cashier checkout running with the sample grocery catalog.*

## What you can do

| Role | Features |
| --- | --- |
| Cashier | Open a cash drawer session, add items by barcode or product search, apply configured discounts, calculate change, and print or save receipts. |
| Admin | Maintain products, prices, and stock, review sales and cash drawer reports, process eligible refunds, and review audit logs. |

Checkout supports cash payments. Use the camera barcode scanner with a webcam, or type the barcode directly.

## Run locally

1. Install **JDK 17 or newer**, **MySQL 8.x**, and **Maven**. NetBeans with Maven support works too.
2. Open [the Maven project folder](POS_Final_Proj/QuickMartPOS/QuickMartPOS) and run its [database.sql](POS_Final_Proj/QuickMartPOS/QuickMartPOS/database.sql) in MySQL Workbench as a database administrator. It creates the database, the application account, terminal **T1**, and sample products.
3. Run these commands from the repository root, or open the Maven project in NetBeans and choose **Run**.

   ```sh
   cd POS_Final_Proj/QuickMartPOS/QuickMartPOS
   mvn compile exec:java
   ```

4. For a fresh local demo, sign in as `cashier` with `cashier123` or `admin` with `admin123`. Use the cashier account to open a drawer with a cash float and try barcode `4800012345678` to add bottled water.

The default database is `quickmart_pos` on `localhost:3306`. For a different local connection, set `QUICKMART_DB_URL`, `QUICKMART_DB_USER`, and `QUICKMART_DB_PASSWORD` before launching. The initial logins are for local demos and should be changed before using real store data.

This is an educational project. See the [project setup notes](POS_Final_Proj/QuickMartPOS/QuickMartPOS/README.txt) for database upgrades, camera setup, and printing.
