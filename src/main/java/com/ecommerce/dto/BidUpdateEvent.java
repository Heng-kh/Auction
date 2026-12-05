package com.ecommerce.dto;

import com.ecommerce.entity.AuctionStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public class BidUpdateEvent {

    private Long auctionId;
    private String eventType;
    private BigDecimal currentPrice;
    private BigDecimal nextMinBid;
    private String bidderName;
    private LocalDateTime bidTime;
    private long totalBids;
    private AuctionStatus status;
    private String winnerName;

    public BidUpdateEvent() {
    }

    public BidUpdateEvent(Long auctionId, String eventType, BigDecimal currentPrice, BigDecimal nextMinBid,
                          String bidderName, LocalDateTime bidTime, long totalBids,
                          AuctionStatus status, String winnerName) {
        this.auctionId = auctionId;
        this.eventType = eventType;
        this.currentPrice = currentPrice;
        this.nextMinBid = nextMinBid;
        this.bidderName = bidderName;
        this.bidTime = bidTime;
        this.totalBids = totalBids;
        this.status = status;
        this.winnerName = winnerName;
    }

    public Long getAuctionId() {
        return auctionId;
    }

    public void setAuctionId(Long auctionId) {
        this.auctionId = auctionId;
    }

    public String getEventType() {
        return eventType;
    }

    public void setEventType(String eventType) {
        this.eventType = eventType;
    }

    public BigDecimal getCurrentPrice() {
        return currentPrice;
    }

    public void setCurrentPrice(BigDecimal currentPrice) {
        this.currentPrice = currentPrice;
    }

    public BigDecimal getNextMinBid() {
        return nextMinBid;
    }

    public void setNextMinBid(BigDecimal nextMinBid) {
        this.nextMinBid = nextMinBid;
    }

    public String getBidderName() {
        return bidderName;
    }

    public void setBidderName(String bidderName) {
        this.bidderName = bidderName;
    }

    public LocalDateTime getBidTime() {
        return bidTime;
    }

    public void setBidTime(LocalDateTime bidTime) {
        this.bidTime = bidTime;
    }

    public long getTotalBids() {
        return totalBids;
    }

    public void setTotalBids(long totalBids) {
        this.totalBids = totalBids;
    }

    public AuctionStatus getStatus() {
        return status;
    }

    public void setStatus(AuctionStatus status) {
        this.status = status;
    }

    public String getWinnerName() {
        return winnerName;
    }

    public void setWinnerName(String winnerName) {
        this.winnerName = winnerName;
    }
}
