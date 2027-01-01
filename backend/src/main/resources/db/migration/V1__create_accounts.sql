CREATE TABLE accounts (
    id UUID PRIMARY KEY,
    name VARCHAR(120) NOT NULL,
    email VARCHAR(254) NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL,
    role VARCHAR(16) NOT NULL CHECK (role IN ('NANO', 'PRO', 'ADMIN')),
    company VARCHAR(160),
    stream VARCHAR(160),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);
