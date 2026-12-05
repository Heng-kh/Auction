package com.ecommerce.repository;

import com.ecommerce.entity.Bid;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface BidRepository extends JpaRepository<Bid, Long> {

    @EntityGraph(attributePaths = {"customer"})
    List<Bid> findByAuctionIdOrderByAmountDescBidTimeAsc(Long auctionId);

    @EntityGraph(attributePaths = {"customer"})
    List<Bid> findByAuctionIdOrderByBidTimeDesc(Long auctionId);

    @EntityGraph(attributePaths = {"customer"})
    Optional<Bid> findTopByAuctionIdOrderByAmountDescBidTimeAsc(Long auctionId);

    @EntityGraph(attributePaths = {"auction", "auction.product"})
    List<Bid> findByCustomerIdOrderByBidTimeDesc(Long customerId);

    long countByAuctionId(Long auctionId);
}
