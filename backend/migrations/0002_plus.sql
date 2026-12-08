-- Equipped PolyPlus-catalog cosmetics, one row per (player, body slot).
CREATE TABLE plus_equipped (
    uuid        TEXT    NOT NULL,
    slot        TEXT    NOT NULL,
    cosmetic_id INTEGER NOT NULL,
    PRIMARY KEY (uuid, slot)
);
