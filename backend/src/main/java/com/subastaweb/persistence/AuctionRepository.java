package com.subastaweb.persistence;

import com.subastaweb.domain.Auction;
import com.subastaweb.domain.AuctionStatus;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AuctionRepository extends JpaRepository<Auction, Long> {

    /** T2-09: mis subastas (más recientes primero). */
    List<Auction> findBySeller_IdOrderByCreatedAtDesc(Long sellerId);

    /** T2-11: consulta de subastas pendientes de moderación. */
    @Query("""
            SELECT a
            FROM Auction a
            WHERE a.status = :status
                AND (CAST(:title AS String) IS NULL OR LOWER(a.title) LIKE LOWER(CONCAT('%', CAST(:title AS String), '%')))
                AND (CAST(:categoryId AS Long) IS NULL OR a.category.id = :categoryId)

            ORDER BY a.createdAt ASC
            """)
    List<Auction> findPendingAuctions(
            @Param("status") AuctionStatus status,
            @Param("title") String title,
            @Param("categoryId") Long categoryId);

    /** T2-12 y T3-14: bloqueo de la subasta durante la moderación y el cierre. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM Auction a WHERE a.id = :id")
    Optional<Auction> findByIdForUpdate(@Param("id") Long id);

    /** T2-13: página del catálogo (más recientes primero, mismo orden del índice ix_auctions_public). */
    @Query(value = "select a from Auction a join fetch a.category "
            + "where a.status in :statuses order by a.createdAt desc, a.id desc",
            countQuery = "select count(a) from Auction a where a.status in :statuses")
    Page<Auction> findPage(
            @Param("statuses") Collection<AuctionStatus> statuses,
            Pageable pageable);

    /** T4-12: filtros públicos antes de aplicar la paginación. */
    @Query(value = """
            select a from Auction a join fetch a.category
            where a.status in :statuses
              and lower(a.title) like :pattern escape '!'
              and (:filterCategory = false or a.category.id = :categoryId)
            order by a.createdAt desc, a.id desc
            """,
            countQuery = """
            select count(a) from Auction a
            where a.status in :statuses
              and lower(a.title) like :pattern escape '!'
              and (:filterCategory = false or a.category.id = :categoryId)
            """)
    Page<Auction> findFilteredPublicPage(
            @Param("statuses") Collection<AuctionStatus> statuses,
            @Param("pattern") String pattern,
            @Param("filterCategory") boolean filterCategory,
            @Param("categoryId") Long categoryId,
            Pageable pageable);

    /** T2-14: detalle con su categoría ya cargada. */
    @Query("select a from Auction a join fetch a.category where a.id = :id")
    Optional<Auction> findWithCategoryById(@Param("id") Long id);

    /** T3-14: ids de subastas ACTIVA cuya fecha final ya llegó (las más antiguas primero). */
    @Query("select a.id from Auction a where a.status = :status and a.endsAt <= :now "
            + "order by a.endsAt asc, a.id asc")
    List<Long> findDueIds(@Param("status") AuctionStatus status, @Param("now") Instant now);
}
