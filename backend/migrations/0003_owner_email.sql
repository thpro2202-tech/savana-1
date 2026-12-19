PRAGMA foreign_keys = ON;

-- Add normalized email identity to users for exclusive owner verification
ALTER TABLE users ADD COLUMN email TEXT;
ALTER TABLE users ADD COLUMN email_norm TEXT;

CREATE UNIQUE INDEX IF NOT EXISTS idx_users_email_norm
  ON users(email_norm)
  WHERE email_norm IS NOT NULL;

-- Fail-safe cleanup: ensure no non-owner account holds admin role
UPDATE users
SET role = 'player'
WHERE role = 'admin'
  AND (email_norm IS NULL OR email_norm != 'thpro2202@gmail.com');

-- Database-level guard: only the sole official owner email may ever hold role = 'admin'
CREATE TRIGGER IF NOT EXISTS trg_users_owner_only_admin_insert
BEFORE INSERT ON users
WHEN NEW.role = 'admin' AND (NEW.email_norm IS NULL OR NEW.email_norm != 'thpro2202@gmail.com')
BEGIN
  SELECT RAISE(ABORT, 'Only the official owner email may hold admin role.');
END;

CREATE TRIGGER IF NOT EXISTS trg_users_owner_only_admin_update
BEFORE UPDATE OF role, email_norm ON users
WHEN NEW.role = 'admin' AND (NEW.email_norm IS NULL OR NEW.email_norm != 'thpro2202@gmail.com')
BEGIN
  SELECT RAISE(ABORT, 'Only the official owner email may hold admin role.');
END;
