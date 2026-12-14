-- RN-15. La restricción UNIQUE (auction_id, position) de V2 sigue vigente.
-- Fallar sin borrar ni elegir archivos si hay posiciones incompatibles.
ALTER TABLE auction_images ADD CONSTRAINT ck_mvp_single_image CHECK (position = 1);
