package com.ecommerce.repository;

import com.ecommerce.entity.AuctionWinner;
import com.ecommerce.entity.WinnerStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface AuctionWinnerRepository extends JpaRepository<AuctionWinner, Long> {

    @EntityGraph(attributePaths = {"auction", "auction.product", "bid", "customer", "order"})
    Optional<AuctionWinner> findWithDetailsById(Long id);

    @EntityGraph(attributePaths = {"auction", "auction.product", "bid", "customer", "order"})
    Optional<AuctionWinner> findByAuctionId(Long auctionId);

    @EntityGraph(attributePaths = {"auction", "auction.product", "bid", "customer", "order"})
    List<AuctionWinner> findAllByOrderByAwardedAtDesc();

    @EntityGraph(attributePaths = {"auction", "auction.product", "bid", "customer", "order"})
    List<AuctionWinner> findByCustomerIdOrderByAwardedAtDesc(Long customerId);

    @EntityGraph(attributePaths = {"auction", "auction.product", "bid", "customer", "order"})
    List<AuctionWinner> findByStatusOrderByAwardedAtDesc(WinnerStatus status);

    boolean existsByAuctionId(Long auctionId);

    long countByStatus(WinnerStatus status);
}
