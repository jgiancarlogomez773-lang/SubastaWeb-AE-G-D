
-- SubastaWeb v4 - T2-17
-- Pruebas de rechazo, reenvio y decisiones conflictivas.
-- Requiere las migraciones V1 a V4.

BEGIN;

DO $$
DECLARE
    v_seller_id BIGINT;
    v_admin_id BIGINT;
    v_admin2_id BIGINT;
    v_category_id BIGINT;
    v_auction_id BIGINT;
    v_constraint TEXT;
    v_rows INTEGER;
    v_now TIMESTAMPTZ;
BEGIN
    -- Crear usuarios de prueba.
    INSERT INTO users (full_name, email, password_hash, role)
    VALUES (
        'Vendedor T2-17',
        't217-vendedor-' || txid_current() || '@example.test',
        'test-hash',
        'USER'
    )
    RETURNING id INTO v_seller_id;

    INSERT INTO users (full_name, email, password_hash, role)
    VALUES (
        'Administrador T2-17',
        't217-admin-' || txid_current() || '@example.test',
        'test-hash',
        'ADMIN'
    )
    RETURNING id INTO v_admin_id;

    INSERT INTO users (full_name, email, password_hash, role)
    VALUES (
        'Segundo administrador T2-17',
        't217-admin2-' || txid_current() || '@example.test',
        'test-hash',
        'ADMIN'
    )
    RETURNING id INTO v_admin2_id;

    SELECT id INTO v_category_id
    FROM categories
    WHERE is_active = TRUE
    ORDER BY id
    LIMIT 1;

    IF v_category_id IS NULL THEN
        RAISE EXCEPTION 'No existen categorias activas';
    END IF;

    -- PRUEBA 1: crear solicitud pendiente.
    INSERT INTO auctions (
        seller_id, category_id, title, description,
        starting_price, duration_hours, status,
        review_round, content_version, rejected_content_version
    )
    VALUES (
        v_seller_id, v_category_id,
        'Subasta de prueba T2-17',
        'Descripcion inicial de la solicitud de prueba.',
        50000, 48, 'PENDIENTE_REVISION', 1, 1, 0
    )
    RETURNING id INTO v_auction_id;

    INSERT INTO auction_status_events (
        auction_id, actor_user_id, event_type,
        from_status, to_status
    )
    VALUES (
        v_auction_id, v_seller_id, 'ENVIADA',
        NULL, 'PENDIENTE_REVISION'
    );

    RAISE NOTICE 'OK 1: solicitud pendiente creada';

    -- PRUEBA 2: rechazar la primera ronda.
    INSERT INTO moderation_reviews (
        auction_id, admin_id, review_round,
        reviewed_version, decision, reason
    )
    VALUES (
        v_auction_id, v_admin_id, 1, 1,
        'RECHAZAR',
        'La descripcion necesita mas detalles.'
    );

    UPDATE auctions
    SET status = 'RECHAZADA',
        rejected_content_version = content_version,
        updated_at = clock_timestamp()
    WHERE id = v_auction_id;

    INSERT INTO auction_status_events (
        auction_id, actor_user_id, event_type,
        from_status, to_status
    )
    VALUES (
        v_auction_id, v_admin_id, 'RECHAZADA',
        'PENDIENTE_REVISION', 'RECHAZADA'
    );

    RAISE NOTICE 'OK 2: rechazo registrado';

    -- PRUEBA 3: impedir otra decision en la primera ronda.
    BEGIN
        INSERT INTO moderation_reviews (
            auction_id, admin_id, review_round,
            reviewed_version, decision
        )
        VALUES (
            v_auction_id, v_admin2_id, 1, 1, 'APROBAR'
        );

        RAISE EXCEPTION 'FALLO 3: doble decision aceptada';

    EXCEPTION WHEN unique_violation THEN
        GET STACKED DIAGNOSTICS
            v_constraint = CONSTRAINT_NAME;

        IF v_constraint <> 'uq_reviews_one_decision_per_round' THEN
            RAISE;
        END IF;

        RAISE NOTICE 'OK 3: doble decision bloqueada en ronda 1';
    END;

    -- PRUEBA 4: corregir y reenviar la solicitud.
    UPDATE auctions
    SET description = 'Descripcion corregida con detalles adicionales.',
        content_version = content_version + 1,
        review_round = review_round + 1,
        status = 'PENDIENTE_REVISION',
        updated_at = clock_timestamp()
    WHERE id = v_auction_id
      AND status = 'RECHAZADA';

    GET DIAGNOSTICS v_rows = ROW_COUNT;

    IF v_rows <> 1 THEN
        RAISE EXCEPTION 'FALLO 4: no se pudo reenviar';
    END IF;

    INSERT INTO auction_status_events (
        auction_id, actor_user_id, event_type,
        from_status, to_status
    )
    VALUES (
        v_auction_id, v_seller_id, 'REENVIADA',
        'RECHAZADA', 'PENDIENTE_REVISION'
    );

    IF NOT EXISTS (
        SELECT 1 FROM auctions
        WHERE id = v_auction_id
          AND review_round = 2
          AND content_version = 2
          AND rejected_content_version = 1
          AND status = 'PENDIENTE_REVISION'
    ) THEN
        RAISE EXCEPTION 'FALLO 4: ronda o version incorrecta';
    END IF;

    RAISE NOTICE 'OK 4: solicitud corregida y reenviada';

    -- PRUEBA 5: simular decision con version desactualizada.
    UPDATE auctions
    SET updated_at = clock_timestamp()
    WHERE id = v_auction_id
      AND status = 'PENDIENTE_REVISION'
      AND review_round = 2
      AND content_version = 1;

    GET DIAGNOSTICS v_rows = ROW_COUNT;

    IF v_rows <> 0 THEN
        RAISE EXCEPTION 'FALLO 5: version desactualizada aceptada';
    END IF;

    RAISE NOTICE 'OK 5: version desactualizada no coincide';

    -- PRUEBA 6: aprobar la segunda ronda.
    v_now := clock_timestamp();

    UPDATE auctions
    SET status = 'ACTIVA',
        approved_at = v_now,
        starts_at = v_now,
        ends_at = v_now + INTERVAL '48 hours',
        updated_at = v_now
    WHERE id = v_auction_id
      AND status = 'PENDIENTE_REVISION'
      AND review_round = 2
      AND content_version = 2;

    GET DIAGNOSTICS v_rows = ROW_COUNT;

    IF v_rows <> 1 THEN
        RAISE EXCEPTION 'FALLO 6: no se pudo aprobar';
    END IF;

    INSERT INTO moderation_reviews (
        auction_id, admin_id, review_round,
        reviewed_version, decision
    )
    VALUES (
        v_auction_id, v_admin_id, 2, 2, 'APROBAR'
    );

    INSERT INTO auction_status_events (
        auction_id, actor_user_id, event_type,
        from_status, to_status
    )
    VALUES (
        v_auction_id, v_admin_id, 'APROBADA',
        'PENDIENTE_REVISION', 'ACTIVA'
    );

    RAISE NOTICE 'OK 6: segunda ronda aprobada';

    -- PRUEBA 7: impedir otra decision en la segunda ronda.
    BEGIN
        INSERT INTO moderation_reviews (
            auction_id, admin_id, review_round,
            reviewed_version, decision, reason
        )
        VALUES (
            v_auction_id, v_admin2_id, 2, 2,
            'RECHAZAR',
            'Segundo intento de moderacion.'
        );

        RAISE EXCEPTION 'FALLO 7: doble decision aceptada';

    EXCEPTION WHEN unique_violation THEN
        GET STACKED DIAGNOSTICS
            v_constraint = CONSTRAINT_NAME;

        IF v_constraint <> 'uq_reviews_one_decision_per_round' THEN
            RAISE;
        END IF;

        RAISE NOTICE 'OK 7: doble decision bloqueada en ronda 2';
    END;

    -- PRUEBA 8: comprobar historial de moderacion.
    SELECT COUNT(*) INTO v_rows
    FROM moderation_reviews
    WHERE auction_id = v_auction_id;

    IF v_rows <> 2 THEN
        RAISE EXCEPTION 'FALLO 8: historial de decisiones incorrecto';
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM moderation_reviews
        WHERE auction_id = v_auction_id
          AND review_round = 1
          AND reviewed_version = 1
          AND decision = 'RECHAZAR'
    ) OR NOT EXISTS (
        SELECT 1 FROM moderation_reviews
        WHERE auction_id = v_auction_id
          AND review_round = 2
          AND reviewed_version = 2
          AND decision = 'APROBAR'
    ) THEN
        RAISE EXCEPTION 'FALLO 8: decisiones incorrectas';
    END IF;

    RAISE NOTICE 'OK 8: historial de decisiones conservado';

    -- PRUEBA 9: comprobar eventos y estado final.
    SELECT COUNT(*) INTO v_rows
    FROM auction_status_events
    WHERE auction_id = v_auction_id;

    IF v_rows <> 4 THEN
        RAISE EXCEPTION 'FALLO 9: historial de eventos incorrecto';
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM auctions
        WHERE id = v_auction_id
          AND status = 'ACTIVA'
          AND review_round = 2
          AND content_version = 2
          AND approved_at IS NOT NULL
          AND starts_at IS NOT NULL
          AND ends_at = starts_at + INTERVAL '48 hours'
    ) THEN
        RAISE EXCEPTION 'FALLO 9: estado final incorrecto';
    END IF;

    RAISE NOTICE 'OK 9: eventos y estado final correctos';

    RAISE NOTICE 'T2-17: 9 de 9 pruebas exitosas';
END;
$$;

-- No conservar los datos de prueba.
ROLLBACK;
