-- Per-room custom roles and server-authoritative permissions.
CREATE TABLE space_roles (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  space_id UUID NOT NULL REFERENCES spaces(id) ON DELETE CASCADE,
  name VARCHAR(40) NOT NULL,
  role_key VARCHAR(16),
  permissions TEXT[] NOT NULL DEFAULT '{}',
  is_system BOOLEAN NOT NULL DEFAULT FALSE,
  created_by UUID REFERENCES users(id) ON DELETE SET NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  UNIQUE (space_id, id),
  CHECK (char_length(btrim(name)) BETWEEN 2 AND 40),
  CHECK (cardinality(permissions) <= 19),
  CHECK (permissions <@ ARRAY[
    'room.edit','room.publish','room.archive','room.delete',
    'roles.manage','members.invite','members.review','members.remove',
    'invites.manage','moments.add','moments.delete_own','moments.delete_any',
    'timeline.read','timeline.pin','comments.create','comments.moderate',
    'film.view','film.edit','film.export'
  ]::TEXT[]),
  CHECK ((is_system AND role_key IS NOT NULL AND role_key IN ('OWNER','ADMIN','MODERATOR','MEMBER'))
      OR (NOT is_system AND role_key IS NULL))
);
CREATE UNIQUE INDEX space_roles_name_unique_idx ON space_roles(space_id, lower(name));
CREATE UNIQUE INDEX space_roles_system_key_unique_idx ON space_roles(space_id,role_key) WHERE role_key IS NOT NULL;
CREATE INDEX space_roles_space_idx ON space_roles(space_id, created_at);

ALTER TABLE space_members ADD COLUMN role_id UUID;

CREATE OR REPLACE FUNCTION momento_seed_space_roles() RETURNS TRIGGER
LANGUAGE plpgsql AS $$
BEGIN
  INSERT INTO space_roles(space_id,name,role_key,permissions,is_system,created_by)
  VALUES
    (NEW.id,'Создатель','OWNER',ARRAY[
      'room.edit','room.publish','room.archive','room.delete','roles.manage',
      'members.invite','members.review','members.remove','invites.manage',
      'moments.add','moments.delete_own','moments.delete_any','timeline.read',
      'timeline.pin','comments.create','comments.moderate','film.view','film.edit','film.export'
    ],TRUE,NEW.owner_id),
    (NEW.id,'Администратор','ADMIN',ARRAY[
      'room.edit','room.publish','members.invite','members.review','members.remove',
      'invites.manage','moments.add','moments.delete_own','moments.delete_any',
      'timeline.read','timeline.pin','comments.create','comments.moderate',
      'film.view','film.edit','film.export'
    ],TRUE,NEW.owner_id),
    (NEW.id,'Модератор','MODERATOR',ARRAY[
      'members.review','members.remove','moments.delete_any','timeline.read',
      'comments.create','comments.moderate','film.view'
    ],TRUE,NEW.owner_id),
    (NEW.id,'Участник','MEMBER',ARRAY[
      'moments.add','moments.delete_own','timeline.read','comments.create','film.view'
    ],TRUE,NEW.owner_id)
  ON CONFLICT DO NOTHING;
  RETURN NEW;
END $$;

-- Seed defaults for existing rooms before enabling the trigger.
INSERT INTO space_roles(space_id,name,role_key,permissions,is_system,created_by)
SELECT s.id,v.name,v.role_key,v.permissions,TRUE,s.owner_id
FROM spaces s
CROSS JOIN LATERAL (VALUES
 ('Создатель','OWNER',ARRAY['room.edit','room.publish','room.archive','room.delete','roles.manage','members.invite','members.review','members.remove','invites.manage','moments.add','moments.delete_own','moments.delete_any','timeline.read','timeline.pin','comments.create','comments.moderate','film.view','film.edit','film.export']::TEXT[]),
 ('Администратор','ADMIN',ARRAY['room.edit','room.publish','members.invite','members.review','members.remove','invites.manage','moments.add','moments.delete_own','moments.delete_any','timeline.read','timeline.pin','comments.create','comments.moderate','film.view','film.edit','film.export']::TEXT[]),
 ('Модератор','MODERATOR',ARRAY['members.review','members.remove','moments.delete_any','timeline.read','comments.create','comments.moderate','film.view']::TEXT[]),
 ('Участник','MEMBER',ARRAY['moments.add','moments.delete_own','timeline.read','comments.create','film.view']::TEXT[])
) AS v(name,role_key,permissions);

UPDATE space_members sm
SET role_id = sr.id
FROM space_roles sr
WHERE sr.space_id=sm.space_id AND sr.role_key=sm.role::TEXT;

-- Ensure every existing room owner is represented by the protected creator role.
INSERT INTO space_members(space_id,user_id,role,role_id)
SELECT s.id,s.owner_id,'OWNER',sr.id
FROM spaces s JOIN space_roles sr ON sr.space_id=s.id AND sr.role_key='OWNER'
ON CONFLICT(space_id,user_id) DO UPDATE
  SET role='OWNER',role_id=EXCLUDED.role_id;

ALTER TABLE space_members
  ADD CONSTRAINT space_members_role_fk
  FOREIGN KEY (space_id,role_id) REFERENCES space_roles(space_id,id);
ALTER TABLE space_members ALTER COLUMN role_id SET NOT NULL;

CREATE TRIGGER spaces_seed_default_roles
AFTER INSERT ON spaces
FOR EACH ROW EXECUTE FUNCTION momento_seed_space_roles();
