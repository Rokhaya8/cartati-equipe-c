-- Hibernate avait créé une contrainte limitée aux 3 rôles du socle.
-- Ajouter des rôles dans l'enum Java ne la modifie pas : sans cette migration, l'insertion échouerait.
ALTER TABLE users DROP CONSTRAINT IF EXISTS users_role_check;
ALTER TABLE users ADD CONSTRAINT users_role_check
    CHECK (role IN ('ADMIN', 'AGENT', 'CLIENT', 'COMMERCANT', 'ENSEIGNANT'));

ALTER TABLE users ADD COLUMN failed_login_attempts integer NOT NULL DEFAULT 0
    CONSTRAINT users_failed_login_attempts_check CHECK (failed_login_attempts >= 0);
