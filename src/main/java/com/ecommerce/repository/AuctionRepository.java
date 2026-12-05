package com.ecommerce.repository;

import com.ecommerce.entity.Auction;
import com.ecommerce.entity.AuctionStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface AuctionRepository extends JpaRepository<Auction, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM Auction a WHERE a.id = :id")
    Optional<Auction> findByIdForUpdate(@Param("id") Long id);

    @EntityGraph(attributePaths = {"product", "product.category"})
    Optional<Auction> findWithProductById(Long id);

    @EntityGraph(attributePaths = {"product", "product.category"})
    List<Auction> findAllByOrderByCreatedAtDesc();

    @EntityGraph(attributePaths = {"product", "product.category"})
    List<Auction> findByStatusOrderByEndTimeAsc(AuctionStatus status);

    @EntityGraph(attributePaths = {"product", "product.category"})
    List<Auction> findByStatusInOrderByStartTimeAsc(Collection<AuctionStatus> statuses);

    List<Auction> findByStatusAndStartTimeLessThanEqual(AuctionStatus status, LocalDateTime time);

    List<Auction> findByStatusAndEndTimeLessThanEqual(AuctionStatus status, LocalDateTime time);

    long countByStatus(AuctionStatus status);

    boolean existsByProductIdAndStatusIn(Long productId, Collection<AuctionStatus> statuses);
}
