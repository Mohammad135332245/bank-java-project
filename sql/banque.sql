-- =========================================================
--  Banque multithread : création de la base de données
--  Membre 1. À exécuter une fois (il efface et recrée tout).
-- =========================================================

DROP DATABASE IF EXISTS banque;
CREATE DATABASE banque CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE banque;

-- ---------- 1. Les clients ----------
CREATE TABLE client (
    id              BIGINT        AUTO_INCREMENT PRIMARY KEY,
    cin             VARCHAR(20)   NOT NULL UNIQUE,
    full_name       VARCHAR(100)  NOT NULL,
    login           VARCHAR(50)   NOT NULL UNIQUE,
    password_hash   CHAR(64)      NOT NULL,              -- SHA-256 en hexadécimal
    monthly_salary  DECIMAL(15,2) NOT NULL DEFAULT 0,
    failed_attempts INT           NOT NULL DEFAULT 0
);

-- ---------- 2. Les comptes (épargne, courant, joint) ----------
CREATE TABLE account (
    id                     BIGINT        AUTO_INCREMENT PRIMARY KEY,
    number                 VARCHAR(20)   NOT NULL UNIQUE,
    type                   ENUM('SAVINGS','CURRENT','JOINT') NOT NULL,
    balance                DECIMAL(15,2) NOT NULL DEFAULT 0,
    status                 ENUM('ACTIVE','BLOCKED','CLOSED') NOT NULL DEFAULT 'ACTIVE',
    -- colonnes du compte épargne (NULL pour les autres)
    interest_rate          DECIMAL(5,4)  NULL,
    max_withdrawals        INT           NULL,
    withdrawals_this_month INT           NULL,
    -- colonne du compte courant
    overdraft_limit        DECIMAL(15,2) NULL,
    -- colonnes du compte joint
    daily_limit            DECIMAL(15,2) NULL,
    withdrawn_today        DECIMAL(15,2) NULL
);

-- ---------- 3. Qui possède quel compte ----------
CREATE TABLE account_owner (
    account_id BIGINT NOT NULL,
    client_id  BIGINT NOT NULL,
    PRIMARY KEY (account_id, client_id),
    FOREIGN KEY (account_id) REFERENCES account(id),
    FOREIGN KEY (client_id)  REFERENCES client(id)
);

-- ---------- 4. Les demandes (compte ou crédit) ----------
CREATE TABLE request (
    id              BIGINT        AUTO_INCREMENT PRIMARY KEY,
    type            ENUM('ACCOUNT','LOAN') NOT NULL,
    client_id       BIGINT        NOT NULL,
    status          ENUM('PENDING','VALIDATED','REFUSED','DONE') NOT NULL DEFAULT 'PENDING',
    handled_by      VARCHAR(100)  NULL,                  -- nom du thread-agent
    created_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    -- demande de compte
    account_type    ENUM('SAVINGS','CURRENT','JOINT') NULL,
    initial_deposit DECIMAL(15,2) NULL,
    -- demande de crédit
    account_id      BIGINT        NULL,
    amount          DECIMAL(15,2) NULL,
    months          INT           NULL,
    FOREIGN KEY (client_id)  REFERENCES client(id),
    FOREIGN KEY (account_id) REFERENCES account(id)
);

-- ---------- 5. Les crédits acceptés ----------
CREATE TABLE loan (
    id          BIGINT        AUTO_INCREMENT PRIMARY KEY,
    client_id   BIGINT        NOT NULL,
    account_id  BIGINT        NOT NULL,
    principal   DECIMAL(15,2) NOT NULL,
    remaining   DECIMAL(15,2) NOT NULL,
    annual_rate DECIMAL(5,4)  NOT NULL,
    months      INT           NOT NULL DEFAULT 12,
    FOREIGN KEY (client_id)  REFERENCES client(id),
    FOREIGN KEY (account_id) REFERENCES account(id)
);

-- ---------- 6. L'historique des opérations (classe Transaction) ----------
CREATE TABLE operation (
    id           BIGINT        AUTO_INCREMENT PRIMARY KEY,
    type         ENUM('DEPOSIT','WITHDRAWAL','TRANSFER','BILL','INTEREST','LOAN_PAYMENT') NOT NULL,
    from_account BIGINT        NULL,                     -- NULL pour un dépôt
    to_account   BIGINT        NULL,                     -- NULL pour un retrait
    amount       DECIMAL(15,2) NOT NULL,
    status       ENUM('SUCCESS','REFUSED') NOT NULL,
    reason       VARCHAR(255)  NULL,
    thread_name  VARCHAR(100)  NOT NULL,
    created_at   DATETIME(3)   NOT NULL,                 -- (3) = millisecondes
    INDEX idx_from (from_account),
    INDEX idx_to   (to_account)
);

-- ---------- 7. Les liquidités de la banque ----------
CREATE TABLE vault (
    id   INT           PRIMARY KEY,
    cash DECIMAL(15,2) NOT NULL
);

-- =========================================================
--  Données de test
-- =========================================================

-- Liquidités de départ
INSERT INTO vault (id, cash) VALUES (1, 1000000.00);

-- 3 clients. Mot de passe = login + "123" (ex. sara123), haché en SHA-256
INSERT INTO client (cin, full_name, login, password_hash, monthly_salary) VALUES
('K100001', 'Sara Alami',     'sara',    SHA2('sara123', 256),    9000.00),
('K100002', 'Ali Bennani',    'ali',     SHA2('ali123', 256),     6500.00),
('K100003', 'Yassine Tazi',   'yassine', SHA2('yassine123', 256), 4000.00);

-- 4 comptes
INSERT INTO account (number, type, balance, interest_rate, max_withdrawals, withdrawals_this_month) VALUES
('ACC-0001', 'SAVINGS', 20000.00, 0.0300, 3, 0);
INSERT INTO account (number, type, balance, overdraft_limit) VALUES
('ACC-0002', 'CURRENT', 5000.00, 1000.00),
('ACC-0003', 'CURRENT', 3000.00,  500.00);
INSERT INTO account (number, type, balance, daily_limit, withdrawn_today) VALUES
('ACC-0004', 'JOINT',  10000.00, 2000.00, 0);

-- Propriétaires : Sara a 1 et 2, Ali a 3, le compte joint 4 est à Sara et Ali
INSERT INTO account_owner (account_id, client_id) VALUES
(1, 1), (2, 1), (3, 2), (4, 1), (4, 2);

-- 30 clients pour les bots de la simulation : bot01 ... bot30 (mot de passe bot123)
INSERT INTO client (cin, full_name, login, password_hash, monthly_salary)
WITH RECURSIVE n(i) AS (SELECT 1 UNION ALL SELECT i + 1 FROM n WHERE i < 30)
SELECT CONCAT('BOT', LPAD(i, 4, '0')), CONCAT('Bot ', i), CONCAT('bot', LPAD(i, 2, '0')),
       SHA2('bot123', 256), 5000.00
FROM n;

-- Un compte courant de 10 000 DH par bot
INSERT INTO account (number, type, balance, overdraft_limit)
WITH RECURSIVE n(i) AS (SELECT 1 UNION ALL SELECT i + 1 FROM n WHERE i < 30)
SELECT CONCAT('BOT-', LPAD(i, 2, '0')), 'CURRENT', 10000.00, 0
FROM n;

INSERT INTO account_owner (account_id, client_id)
SELECT a.id, c.id
FROM account a JOIN client c ON a.number = CONCAT('BOT-', SUBSTRING(c.login, 4))
WHERE c.login LIKE 'bot%';
