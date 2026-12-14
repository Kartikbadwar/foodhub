-- One database per service: services never read each other's tables (they talk through APIs and events).
CREATE DATABASE auth_db;
CREATE DATABASE restaurant_db;
CREATE DATABASE order_db;
CREATE DATABASE payment_db;
CREATE DATABASE notification_db;
