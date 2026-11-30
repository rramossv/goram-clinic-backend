-- Sello del medico (imagen PNG, como la firma): sale junto a la firma en
-- recetas, constancias e incapacidades. Cada medico carga el suyo.
ALTER TABLE usuarios ADD COLUMN sello_imagen TEXT;
