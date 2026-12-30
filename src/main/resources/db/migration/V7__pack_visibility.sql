-- A pack can be hidden: its entries are paused (never deleted), it is never installed again on its own, and it stays
-- listed so that it can be shown again. Hiding a pack that was never installed just records that it is not wanted.
ALTER TABLE installed_pack ADD COLUMN visible BOOLEAN NOT NULL DEFAULT TRUE;
