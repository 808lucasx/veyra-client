-- Veyra: every player who signs in owns every cosmetic and emote.
-- Run once after the first start (the backend creates the schema), as the database owner.
-- Idempotent.

INSERT INTO role (name, color, position, permissions, created_at)
SELECT 'Veyra', 10980346, 1, 65536, now()          -- 65536 = EQUIP_ANY_COSMETIC
WHERE NOT EXISTS (SELECT 1 FROM role WHERE name = 'Veyra');

CREATE OR REPLACE FUNCTION veyra_grant_all() RETURNS trigger AS $$
BEGIN
	INSERT INTO user_role (user_id, role_id)
	SELECT NEW.id, id FROM role WHERE name = 'Veyra'
	ON CONFLICT DO NOTHING;
	RETURN NEW;
END
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS veyra_grant_all ON "user";
CREATE TRIGGER veyra_grant_all AFTER INSERT ON "user"
	FOR EACH ROW EXECUTE FUNCTION veyra_grant_all();

INSERT INTO user_role (user_id, role_id)
SELECT u.id, r.id FROM "user" u CROSS JOIN role r WHERE r.name = 'Veyra'
ON CONFLICT DO NOTHING;

-- Owner / creator of Veyra: snowielucas (efc44938-61db-40f0-9534-a42f683c9cff).
-- Top role (above Admin) with ADMINISTRATOR (1); colour = Veyra violet #7C3AED.
INSERT INTO role (name, color, position, permissions, created_at)
SELECT 'Owner', 8141549, 10, 1, now()
WHERE NOT EXISTS (SELECT 1 FROM role WHERE name = 'Owner');

INSERT INTO user_role (user_id, role_id)
SELECT u.id, r.id FROM "user" u CROSS JOIN role r
WHERE u.minecraft_uuid = 'efc44938-61db-40f0-9534-a42f683c9cff' AND r.name = 'Owner'
ON CONFLICT DO NOTHING;
