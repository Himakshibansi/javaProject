# BidMatrix - Real-Time Auction System (Core Java + JDBC + MySQL)

## 1. One-time setup
1. Install JDK 11 or newer (17 recommended) and MySQL 8.
2. Download the MySQL JDBC driver (Connector/J, "Platform Independent" zip) from
   https://dev.mysql.com/downloads/connector/j/  and copy `mysql-connector-j-x.y.z.jar` into the `lib/` folder.
   (Or: https://repo1.maven.org/maven2/com/mysql/mysql-connector-j/8.4.0/mysql-connector-j-8.4.0.jar)
3. Open `config/db.properties` and put YOUR MySQL password in `db.password`.
   You do NOT need to create tables: the app creates the database and tables by itself on first start.

## 2. Run
Windows:  double-click `run.bat`  (or in PowerShell:  .\run.bat)
Mac/Linux: ./run.sh

First run creates an admin account:  username `admin`   password `Admin@123`

## 3. What to try
1. Register a SELLER and two BIDDER accounts (menu 4).
2. Login as SELLER -> Add product -> Create auction (start now, duration 2 minutes).
3. Login as BIDDER -> Browse live auctions -> open one -> place bids.
   Log in as the other bidder, outbid the first one, then log back in as the first one: you get an "OUTBID" notification.
4. Login as ADMIN -> "Simulate competing bidders" to watch several threads bid at once.
5. When the timer ends the auction closes by itself: winner declared, result saved, summary file in data/summaries/.
6. ADMIN -> Statistics, Highest-value sales, Export CSV (files in data/export/).

## 4. Project map
model/        data classes (User -> Admin/Seller/Bidder, Product, Auction, Bid ...)
dao/          ALL SQL lives here (PreparedStatement only)
service/      business rules + transactions
concurrency/  LiveAuction (monitor), AuctionScheduler, BoundedBuffer (producer-consumer), bots, race demo
ui/           console menus (MainMenu, BidderMenu, SellerMenu, AdminMenu)
util/         DB connection, password hashing, CSV, validation, demos
sql/schema.sql  table definitions (run automatically)
