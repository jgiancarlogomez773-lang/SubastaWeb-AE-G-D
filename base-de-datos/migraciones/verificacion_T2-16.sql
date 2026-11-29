-- SubastaWeb v4 - T2-16
-- Verificacion de integridad de rondas, versiones y estados.
-- Requiere las migraciones V1 a V4.

BEGIN;

DO $$
DECLARE
    v_seller_id BIGINT;
    v_admin_id BIGINT;
    v_category_id BIGINT;
    v_auction_id BIGINT;
    v_constraint TEXT;
BEGIN
    -- Crear usuarios temporales de prueba.
    INSERT INTO users (full_name, email, password_hash, role)
    VALUES (
        'Vendedor prueba T2-16',
        't216-vendedor-' || txid_current() || '@example.test',
        'test-hash',
        'USER'
    )
    RETURNING id INTO v_seller_id;

    INSERT INTO users (full_name, email, password_hash, role)
    VALUES (
        'Administrador prueba T2-16',
        't216-admin-' || txid_current() || '@example.test',
        'test-hash',
        'ADMIN'
    )
    RETURNING id INTO v_admin_id;

    SELECT id INTO v_category_id
    FROM categories
    WHERE is_active = TRUE
    ORDER BY id
    LIMIT 1;

    IF v_category_id IS NULL THEN
        RAISE EXCEPTION 'No existen categorias activas';
    END IF;

    -- PRUEBA 1: subasta con ronda y version validas.
    INSERT INTO auctions (
        seller_id, category_id, title, description,
        starting_price, duration_hours, status,
        review_round, content_version, rejected_content_version
    )
    VALUES (
        v_seller_id, v_category_id,
        'Subasta de prueba T2-16',
        'Descripcion valida para verificar las restricciones.',
        50000, 48, 'PENDIENTE_REVISION',
        1, 1, 0
    )
    RETURNING id INTO v_auction_id;

    RAISE NOTICE 'OK 1: subasta valida aceptada';

    -- PRUEBA 2: ronda invalida.
    BEGIN
        UPDATE auctions
        SET review_round = 0
        WHERE id = v_auction_id;

        RAISE EXCEPTION 'FALLO 2: ronda invalida aceptada';
    EXCEPTION WHEN check_violation THEN
        GET STACKED DIAGNOSTICS v_constraint = CONSTRAINT_NAME;
        IF v_constraint <> 'ck_auctions_round' THEN
            RAISE;
        END IF;
        RAISE NOTICE 'OK 2: ronda invalida rechazada';
    END;

    -- PRUEBA 3: version invalida.
    BEGIN
        UPDATE auctions
        SET content_version = 0
        WHERE id = v_auction_id;

        RAISE EXCEPTION 'FALLO 3: version invalida aceptada';
    EXCEPTION WHEN check_violation THEN
        GET STACKED DIAGNOSTICS v_constraint = CONSTRAINT_NAME;
        IF v_constraint <> 'ck_auctions_version' THEN
            RAISE;
        END IF;
        RAISE NOTICE 'OK 3: version invalida rechazada';
    END;

    -- PRUEBA 4: version rechazada negativa.
    BEGIN
        UPDATE auctions
        SET rejected_content_version = -1
        WHERE id = v_auction_id;

        RAISE EXCEPTION 'FALLO 4: version negativa aceptada';
    EXCEPTION WHEN check_violation THEN
        GET STACKED DIAGNOSTICS v_constraint = CONSTRAINT_NAME;
        IF v_constraint <> 'ck_auctions_rejected_version' THEN
            RAISE;
        END IF;
        RAISE NOTICE 'OK 4: version rechazada negativa bloqueada';
    END;

    -- PRUEBA 5: version rechazada superior a la actual.
    BEGIN
        UPDATE auctions
        SET rejected_content_version = 2
        WHERE id = v_auction_id;

        RAISE EXCEPTION 'FALLO 5: version futura aceptada';
    EXCEPTION WHEN check_violation THEN
        GET STACKED DIAGNOSTICS v_constraint = CONSTRAINT_NAME;
        IF v_constraint <> 'ck_auctions_rejected_version' THEN
            RAISE;
        END IF;
        RAISE NOTICE 'OK 5: version rechazada futura bloqueada';
    END;

    -- PRUEBA 6: estado inexistente.
    BEGIN
        UPDATE auctions
        SET status = 'INVALIDO'
        WHERE id = v_auction_id;

        RAISE EXCEPTION 'FALLO 6: estado invalido aceptado';
    EXCEPTION WHEN check_violation THEN
        GET STACKED DIAGNOSTICS v_constraint = CONSTRAINT_NAME;
        IF v_constraint <> 'ck_auctions_status' THEN
            RAISE;
        END IF;
        RAISE NOTICE 'OK 6: estado invalido rechazado';
    END;

    -- PRUEBA 7: activacion sin fechas.
    BEGIN
        UPDATE auctions
        SET status = 'ACTIVA'
        WHERE id = v_auction_id;

        RAISE EXCEPTION 'FALLO 7: activacion sin fechas aceptada';
    EXCEPTION WHEN check_violation THEN
        GET STACKED DIAGNOSTICS v_constraint = CONSTRAINT_NAME;
        IF v_constraint <> 'ck_auctions_approval_dates' THEN
            RAISE;
        END IF;
        RAISE NOTICE 'OK 7: activacion sin fechas bloqueada';
    END;

    -- PRUEBA 8: decision con ronda invalida.
    BEGIN
        INSERT INTO moderation_reviews (
            auction_id, admin_id, review_round,
            reviewed_version, decision
        )
        VALUES (
            v_auction_id, v_admin_id, 0, 1, 'APROBAR'
        );

        RAISE EXCEPTION 'FALLO 8: decision con ronda invalida';
    EXCEPTION WHEN check_violation THEN
        GET STACKED DIAGNOSTICS v_constraint = CONSTRAINT_NAME;
        IF v_constraint <> 'ck_reviews_round' THEN
            RAISE;
        END IF;
        RAISE NOTICE 'OK 8: decision con ronda invalida bloqueada';
    END;

    -- PRUEBA 9: decision con version invalida.
    BEGIN
        INSERT INTO moderation_reviews (
            auction_id, admin_id, review_round,
            reviewed_version, decision
        )
        VALUES (
            v_auction_id, v_admin_id, 1, 0, 'APROBAR'
        );

        RAISE EXCEPTION 'FALLO 9: decision con version invalida';
    EXCEPTION WHEN check_violation THEN
        GET STACKED DIAGNOSTICS v_constraint = CONSTRAINT_NAME;
        IF v_constraint <> 'ck_reviews_round' THEN
            RAISE;
        END IF;
        RAISE NOTICE 'OK 9: decision con version invalida bloqueada';
    END;

    RAISE NOTICE 'T2-16: 9 de 9 pruebas exitosas';
END;
$$;

ROLLBACK;