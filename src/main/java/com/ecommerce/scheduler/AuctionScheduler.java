package com.ecommerce.scheduler;

import com.ecommerce.service.AuctionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class AuctionScheduler {

    private static final Logger log = LoggerFactory.getLogger(AuctionScheduler.class);

    private final AuctionService auctionService;

    public AuctionScheduler(AuctionService auctionService) {
        this.auctionService = auctionService;
    }

    @Scheduled(fixedDelay = 15000)
    public void processAuctionLifecycles() {
        try {
            auctionService.activateDueAuctions();
        } catch (Exception ex) {
            log.error("Failed to activate due auctions: {}", ex.getMessage(), ex);
        }

        try {
            auctionService.closeExpiredAuctions();
        } catch (Exception ex) {
            log.error("Failed to close expired auctions: {}", ex.getMessage(), ex);
        }
    }
}
