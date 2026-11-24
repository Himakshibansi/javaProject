-- BidMatrix schema. Safe to run many times (IF NOT EXISTS). The app runs this file automatically at start-up.

CREATE TABLE IF NOT EXISTS users (
    id            INT AUTO_INCREMENT PRIMARY KEY,
    username      VARCHAR(50)  NOT NULL UNIQUE,
    email         VARCHAR(100) NOT NULL UNIQUE,
    password_hash VARCHAR(200) NOT NULL,
    role          ENUM('ADMIN','SELLER','BIDDER') NOT NULL,
    active        BOOLEAN NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS categories (
    id   INT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(60) NOT NULL UNIQUE
);

CREATE TABLE IF NOT EXISTS products (
    id          INT AUTO_INCREMENT PRIMARY KEY,
    seller_id   INT NOT NULL,
    category_id INT NOT NULL,
    name        VARCHAR(100) NOT NULL,
    description VARCHAR(500),
    FOREIGN KEY (seller_id)   REFERENCES users(id),
    FOREIGN KEY (category_id) REFERENCES categories(id)
);

CREATE TABLE IF NOT EXISTS auctions (
    id                INT AUTO_INCREMENT PRIMARY KEY,
    product_id        INT NOT NULL,
    starting_price    BIGINT NOT NULL CHECK (starting_price > 0),
    min_increment     BIGINT NOT NULL CHECK (min_increment > 0),
    start_time        DATETIME NOT NULL,
    end_time          DATETIME NOT NULL,
    status            ENUM('SCHEDULED','ACTIVE','CLOSED','CANCELLED') NOT NULL DEFAULT 'SCHEDULED',
    highest_bid       BIGINT NULL,
    highest_bidder_id INT NULL,
    FOREIGN KEY (product_id)        REFERENCES products(id),
    FOREIGN KEY (highest_bidder_id) REFERENCES users(id),
    CHECK (end_time > start_time)
);

CREATE TABLE IF NOT EXISTS bids (
    id         INT AUTO_INCREMENT PRIMARY KEY,
    auction_id INT NOT NULL,
    bidder_id  INT NOT NULL,
    amount     BIGINT NOT NULL CHECK (amount > 0),
    placed_at  DATETIME(3) NOT NULL,
    FOREIGN KEY (auction_id) REFERENCES auctions(id),
    FOREIGN KEY (bidder_id)  REFERENCES users(id),
    INDEX idx_bids_auction (auction_id, amount)
);

CREATE TABLE IF NOT EXISTS auction_results (
    id             INT AUTO_INCREMENT PRIMARY KEY,
    auction_id     INT NOT NULL UNIQUE,
    winner_id      INT NULL,
    winning_amount BIGINT NULL,
    closed_at      DATETIME NOT NULL,
    FOREIGN KEY (auction_id) REFERENCES auctions(id),
    FOREIGN KEY (winner_id)  REFERENCES users(id)
);

CREATE TABLE IF NOT EXISTS notifications (
    id         INT AUTO_INCREMENT PRIMARY KEY,
    user_id    INT NOT NULL,
    message    VARCHAR(500) NOT NULL,
    is_read    BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    INDEX idx_user_unread (user_id, is_read)
);
