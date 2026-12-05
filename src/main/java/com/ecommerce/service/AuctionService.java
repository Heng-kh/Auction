package com.ecommerce.service;

import com.ecommerce.dto.AuctionRequest;
import com.ecommerce.dto.AuctionResponse;
import com.ecommerce.dto.AuctionWinnerResponse;
import com.ecommerce.dto.BidResponse;
import com.ecommerce.dto.BidUpdateEvent;
import com.ecommerce.dto.CreateWinnerOrderRequest;
import com.ecommerce.dto.PlaceBidRequest;
import com.ecommerce.entity.Auction;
import com.ecommerce.entity.AuctionStatus;
import com.ecommerce.entity.AuctionWinner;
import com.ecommerce.entity.Bid;
import com.ecommerce.entity.Customer;
import com.ecommerce.entity.Order;
import com.ecommerce.entity.OrderItem;
import com.ecommerce.entity.OrderStatus;
import com.ecommerce.entity.Payment;
import com.ecommerce.entity.PaymentMethod;
import com.ecommerce.entity.PaymentStatus;
import com.ecommerce.entity.Product;
import com.ecommerce.entity.WinnerStatus;
import com.ecommerce.exception.BadRequestException;
import com.ecommerce.exception.ConflictException;
import com.ecommerce.exception.ResourceNotFoundException;
import com.ecommerce.repository.AuctionRepository;
import com.ecommerce.repository.AuctionWinnerRepository;
import com.ecommerce.repository.BidRepository;
import com.ecommerce.repository.CustomerRepository;
import com.ecommerce.repository.OrderRepository;
import com.ecommerce.repository.PaymentRepository;
import com.ecommerce.repository.ProductRepository;
import org.springframework.data.domain.Sort;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class AuctionService {

    private static final DateTimeFormatter ORDER_TIME_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final AuctionRepository auctionRepository;
    private final BidRepository bidRepository;
    private final AuctionWinnerRepository auctionWinnerRepository;
    private final ProductRepository productRepository;
    private final CustomerRepository customerRepository;
    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final SimpMessagingTemplate messagingTemplate;

    public AuctionService(AuctionRepository auctionRepository,
                          BidRepository bidRepository,
                          AuctionWinnerRepository auctionWinnerRepository,
                          ProductRepository productRepository,
                          CustomerRepository customerRepository,
                          OrderRepository orderRepository,
                          PaymentRepository paymentRepository,
                          SimpMessagingTemplate messagingTemplate) {
        this.auctionRepository = auctionRepository;
        this.bidRepository = bidRepository;
        this.auctionWinnerRepository = auctionWinnerRepository;
        this.productRepository = productRepository;
        this.customerRepository = customerRepository;
        this.orderRepository = orderRepository;
        this.paymentRepository = paymentRepository;
        this.messagingTemplate = messagingTemplate;
    }

    public List<AuctionResponse> getAllAuctions() {
        return auctionRepository.findAllByOrderByCreatedAtDesc()
                .stream()
                .map(this::mapToAuctionResponse)
                .toList();
    }

    public List<AuctionResponse> getStorefrontAuctions() {
        LocalDateTime cutoff = LocalDateTime.now().minusDays(14);

        List<Auction> active = auctionRepository.findByStatusOrderByEndTimeAsc(AuctionStatus.ACTIVE);
        List<Auction> scheduled = auctionRepository.findByStatusInOrderByStartTimeAsc(List.of(AuctionStatus.SCHEDULED));
        List<Auction> recentlyEnded = auctionRepository.findByStatusOrderByEndTimeAsc(AuctionStatus.ENDED)
                .stream()
                .filter(a -> a.getEndTime() != null && a.getEndTime().isAfter(cutoff))
                .sorted(Comparator.comparing(Auction::getEndTime).reversed())
                .limit(10)
                .toList();

        List<AuctionResponse> result = new ArrayList<>(active.size() + scheduled.size() + recentlyEnded.size());
        active.forEach(a -> result.add(mapToAuctionResponse(a)));
        scheduled.forEach(a -> result.add(mapToAuctionResponse(a)));
        recentlyEnded.forEach(a -> result.add(mapToAuctionResponse(a)));
        return result;
    }

    public AuctionResponse getAuctionById(Long id) {
        Auction auction = auctionRepository.findWithProductById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Auction", "id", id));
        return mapToAuctionResponse(auction);
    }

    @Transactional
    public AuctionResponse createAuction(AuctionRequest request) {
        validateAuctionRequest(request);

        Product product = productRepository.findWithCategoryById(request.getProductId())
                .orElseThrow(() -> new ResourceNotFoundException("Product", "id", request.getProductId()));

        LocalDateTime now = LocalDateTime.now();
        BigDecimal startingPrice = request.getStartingPrice().setScale(2, RoundingMode.HALF_UP);
        BigDecimal minIncrement = request.getMinIncrement().setScale(2, RoundingMode.HALF_UP);
        BigDecimal reservePrice = request.getReservePrice() != null
                ? request.getReservePrice().setScale(2, RoundingMode.HALF_UP)
                : null;

        Auction auction = new Auction();
        auction.setProduct(product);
        auction.setTitle(request.getTitle().trim());
        auction.setStartingPrice(startingPrice);
        auction.setCurrentPrice(startingPrice);
        auction.setReservePrice(reservePrice);
        auction.setMinIncrement(minIncrement);
        auction.setStartTime(request.getStartTime());
        auction.setEndTime(request.getEndTime());
        auction.setStatus(!request.getStartTime().isAfter(now) ? AuctionStatus.ACTIVE : AuctionStatus.SCHEDULED);

        Auction saved = auctionRepository.save(auction);
        if (saved != null) {
            auction = saved;
        }
        return mapToAuctionResponse(auction);
    }

    @Transactional
    public AuctionResponse updateAuction(Long id, AuctionRequest request) {
        validateAuctionRequest(request);

        Auction auction = auctionRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Auction", "id", id));

        if (auction.getStatus() == AuctionStatus.ENDED || auction.getStatus() == AuctionStatus.CANCELLED) {
            throw new BadRequestException("Cannot update an auction with status " + auction.getStatus());
        }

        Product product = productRepository.findWithCategoryById(request.getProductId())
                .orElseThrow(() -> new ResourceNotFoundException("Product", "id", request.getProductId()));

        long bidCount = bidRepository.countByAuctionId(id);
        BigDecimal startingPrice = request.getStartingPrice().setScale(2, RoundingMode.HALF_UP);
        BigDecimal minIncrement = request.getMinIncrement().setScale(2, RoundingMode.HALF_UP);
        BigDecimal reservePrice = request.getReservePrice() != null
                ? request.getReservePrice().setScale(2, RoundingMode.HALF_UP)
                : null;

        if (bidCount > 0) {
            if (!auction.getProduct().getId().equals(product.getId())) {
                throw new ConflictException("Cannot change auction product after bids have been placed");
            }
            if (auction.getStartingPrice().compareTo(startingPrice) != 0) {
                throw new ConflictException("Cannot change starting price after bids have been placed");
            }
        } else {
            auction.setProduct(product);
            auction.setStartingPrice(startingPrice);
            auction.setCurrentPrice(startingPrice);
            LocalDateTime now = LocalDateTime.now();
            auction.setStatus(!request.getStartTime().isAfter(now) ? AuctionStatus.ACTIVE : AuctionStatus.SCHEDULED);
        }

        auction.setTitle(request.getTitle().trim());
        auction.setReservePrice(reservePrice);
        auction.setMinIncrement(minIncrement);
        auction.setStartTime(request.getStartTime());
        auction.setEndTime(request.getEndTime());

        Auction saved = auctionRepository.save(auction);
        if (saved != null) {
            auction = saved;
        }
        return mapToAuctionResponse(auction);
    }

    @Transactional
    public void deleteAuction(Long id) {
        Auction auction = auctionRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Auction", "id", id));

        if (bidRepository.countByAuctionId(id) > 0) {
            throw new ConflictException("Cannot delete auction because bids have already been placed");
        }
        if (auctionWinnerRepository.existsByAuctionId(id)) {
            throw new ConflictException("Cannot delete auction because a winner record exists");
        }
        auctionRepository.delete(auction);
    }

    public List<BidResponse> getBidsForAuction(Long auctionId) {
        if (!auctionRepository.existsById(auctionId)) {
            throw new ResourceNotFoundException("Auction", "id", auctionId);
        }
        return bidRepository.findByAuctionIdOrderByBidTimeDesc(auctionId)
                .stream()
                .map(this::mapToBidResponse)
                .toList();
    }

    public List<BidResponse> getAllBids() {
        return bidRepository.findAll(Sort.by(Sort.Direction.DESC, "bidTime"))
                .stream()
                .map(this::mapToBidResponse)
                .toList();
    }

    public List<BidResponse> getBidsByUsername(String username) {
        Customer customer = customerRepository.findByUserUsername(username)
                .orElseThrow(() -> new ResourceNotFoundException("Customer profile not found for user: " + username));
        return bidRepository.findByCustomerIdOrderByBidTimeDesc(customer.getId())
                .stream()
                .map(this::mapToBidResponse)
                .toList();
    }

    @Transactional
    public BidResponse placeBid(Long auctionId, String username, boolean isAdmin, PlaceBidRequest request) {
        if (request == null || request.getAmount() == null || request.getAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BadRequestException("Bid amount must be greater than 0");
        }

        Auction auction = auctionRepository.findByIdForUpdate(auctionId)
                .orElseThrow(() -> new ResourceNotFoundException("Auction", "id", auctionId));

        LocalDateTime now = LocalDateTime.now();

        if (auction.getStatus() == AuctionStatus.ENDED || auction.getStatus() == AuctionStatus.CANCELLED) {
            throw new BadRequestException("Cannot place bid because auction is " + auction.getStatus().name());
        }
        if (!auction.getEndTime().isAfter(now)) {
            throw new BadRequestException("Cannot place bid because auction has already ended");
        }
        if (auction.getStatus() == AuctionStatus.SCHEDULED) {
            if (auction.getStartTime().isAfter(now)) {
                throw new BadRequestException("Auction has not started yet");
            }
            auction.setStatus(AuctionStatus.ACTIVE);
        }

        Customer bidder = resolveBidderCustomer(username, isAdmin, request.getCustomerId());

        long existingBidCount = bidRepository.countByAuctionId(auctionId);
        BigDecimal basePrice = auction.getCurrentPrice() != null
                ? auction.getCurrentPrice()
                : auction.getStartingPrice();
        BigDecimal requiredMin = existingBidCount == 0
                ? basePrice
                : basePrice.add(auction.getMinIncrement());

        BigDecimal bidAmount = request.getAmount().setScale(2, RoundingMode.HALF_UP);
        if (bidAmount.compareTo(requiredMin) < 0) {
            throw new ConflictException(
                    "Bid amount is too low. Minimum required bid is $"
                            + requiredMin.setScale(2, RoundingMode.HALF_UP).toPlainString());
        }

        Bid bid = new Bid(auction, bidder, bidAmount, now);
        Bid savedBid = bidRepository.save(bid);
        if (savedBid != null) {
            bid = savedBid;
        }

        auction.setCurrentPrice(bidAmount);
        Auction savedAuction = auctionRepository.save(auction);
        if (savedAuction != null) {
            auction = savedAuction;
        }

        long totalBids = existingBidCount + 1;
        BigDecimal nextMinBid = bidAmount.add(auction.getMinIncrement());

        BidUpdateEvent event = new BidUpdateEvent(
                auction.getId(),
                "BID_PLACED",
                bidAmount,
                nextMinBid,
                bidder.getFullName(),
                bid.getBidTime(),
                totalBids,
                auction.getStatus(),
                null
        );
        broadcastEvent(auction.getId(), event);

        return mapToBidResponse(bid);
    }

    @Transactional
    public AuctionResponse closeAuction(Long auctionId) {
        Auction auction = auctionRepository.findByIdForUpdate(auctionId)
                .orElseThrow(() -> new ResourceNotFoundException("Auction", "id", auctionId));

        if (auction.getStatus() == AuctionStatus.ENDED) {
            return mapToAuctionResponse(auction);
        }
        if (auction.getStatus() == AuctionStatus.CANCELLED) {
            throw new BadRequestException("Cannot close a cancelled auction");
        }

        auction.setStatus(AuctionStatus.ENDED);
        Auction savedAuction = auctionRepository.save(auction);
        if (savedAuction != null) {
            auction = savedAuction;
        }

        Optional<Bid> topBidOpt = bidRepository.findTopByAuctionIdOrderByAmountDescBidTimeAsc(auctionId);
        String winnerName = null;

        if (topBidOpt.isPresent()) {
            Bid topBid = topBidOpt.get();
            BigDecimal reservePrice = auction.getReservePrice();
            boolean meetsReserve = reservePrice == null || topBid.getAmount().compareTo(reservePrice) >= 0;

            if (meetsReserve && !auctionWinnerRepository.existsByAuctionId(auctionId)) {
                AuctionWinner winner = new AuctionWinner();
                winner.setAuction(auction);
                winner.setBid(topBid);
                winner.setCustomer(topBid.getCustomer());
                winner.setWinningAmount(topBid.getAmount());
                winner.setStatus(WinnerStatus.PENDING_PAYMENT);
                winner.setAwardedAt(LocalDateTime.now());
                auctionWinnerRepository.save(winner);
                winnerName = topBid.getCustomer().getFullName();
            } else if (meetsReserve) {
                winnerName = auctionWinnerRepository.findByAuctionId(auctionId)
                        .map(w -> w.getCustomer().getFullName())
                        .orElse(null);
            }
        }

        long totalBids = bidRepository.countByAuctionId(auctionId);
        BigDecimal currentPrice = auction.getCurrentPrice() != null
                ? auction.getCurrentPrice()
                : auction.getStartingPrice();
        BigDecimal nextMinBid = totalBids == 0
                ? currentPrice
                : currentPrice.add(auction.getMinIncrement());

        BidUpdateEvent event = new BidUpdateEvent(
                auction.getId(),
                "AUCTION_ENDED",
                currentPrice,
                nextMinBid,
                topBidOpt.map(b -> b.getCustomer().getFullName()).orElse(null),
                topBidOpt.map(Bid::getBidTime).orElse(LocalDateTime.now()),
                totalBids,
                AuctionStatus.ENDED,
                winnerName
        );
        broadcastEvent(auctionId, event);

        return mapToAuctionResponse(auction);
    }

    @Transactional
    public AuctionResponse cancelAuction(Long auctionId) {
        Auction auction = auctionRepository.findByIdForUpdate(auctionId)
                .orElseThrow(() -> new ResourceNotFoundException("Auction", "id", auctionId));

        if (auction.getStatus() == AuctionStatus.CANCELLED) {
            return mapToAuctionResponse(auction);
        }
        if (auction.getStatus() == AuctionStatus.ENDED) {
            throw new BadRequestException("Cannot cancel an auction that has already ended");
        }

        auction.setStatus(AuctionStatus.CANCELLED);
        Auction saved = auctionRepository.save(auction);
        if (saved != null) {
            auction = saved;
        }

        long totalBids = bidRepository.countByAuctionId(auctionId);
        BigDecimal currentPrice = auction.getCurrentPrice() != null
                ? auction.getCurrentPrice()
                : auction.getStartingPrice();
        BigDecimal nextMinBid = totalBids == 0
                ? currentPrice
                : currentPrice.add(auction.getMinIncrement());

        BidUpdateEvent event = new BidUpdateEvent(
                auction.getId(),
                "AUCTION_CANCELLED",
                currentPrice,
                nextMinBid,
                null,
                LocalDateTime.now(),
                totalBids,
                AuctionStatus.CANCELLED,
                null
        );
        broadcastEvent(auctionId, event);

        return mapToAuctionResponse(auction);
    }

    @Transactional
    public void activateDueAuctions() {
        LocalDateTime now = LocalDateTime.now();
        List<Auction> dueAuctions = auctionRepository.findByStatusAndStartTimeLessThanEqual(
                AuctionStatus.SCHEDULED, now);

        for (Auction auction : dueAuctions) {
            if (!auction.getEndTime().isAfter(now)) {
                closeAuction(auction.getId());
                continue;
            }
            auction.setStatus(AuctionStatus.ACTIVE);
            auctionRepository.save(auction);

            long totalBids = bidRepository.countByAuctionId(auction.getId());
            BigDecimal currentPrice = auction.getCurrentPrice() != null
                    ? auction.getCurrentPrice()
                    : auction.getStartingPrice();
            BigDecimal nextMinBid = totalBids == 0
                    ? currentPrice
                    : currentPrice.add(auction.getMinIncrement());

            BidUpdateEvent event = new BidUpdateEvent(
                    auction.getId(),
                    "AUCTION_STARTED",
                    currentPrice,
                    nextMinBid,
                    null,
                    now,
                    totalBids,
                    AuctionStatus.ACTIVE,
                    null
            );
            broadcastEvent(auction.getId(), event);
        }
    }

    @Transactional
    public void closeExpiredAuctions() {
        LocalDateTime now = LocalDateTime.now();
        List<Auction> expiredActive = auctionRepository.findByStatusAndEndTimeLessThanEqual(
                AuctionStatus.ACTIVE, now);
        for (Auction auction : expiredActive) {
            closeAuction(auction.getId());
        }

        List<Auction> expiredScheduled = auctionRepository.findByStatusAndEndTimeLessThanEqual(
                AuctionStatus.SCHEDULED, now);
        for (Auction auction : expiredScheduled) {
            closeAuction(auction.getId());
        }
    }

    public List<AuctionWinnerResponse> getAllWinners() {
        return auctionWinnerRepository.findAllByOrderByAwardedAtDesc()
                .stream()
                .map(this::mapToWinnerResponse)
                .toList();
    }

    public List<AuctionWinnerResponse> getWinnersByUsername(String username) {
        Customer customer = customerRepository.findByUserUsername(username)
                .orElseThrow(() -> new ResourceNotFoundException("Customer profile not found for user: " + username));
        return auctionWinnerRepository.findByCustomerIdOrderByAwardedAtDesc(customer.getId())
                .stream()
                .map(this::mapToWinnerResponse)
                .toList();
    }

    public AuctionWinnerResponse getWinnerById(Long id) {
        AuctionWinner winner = auctionWinnerRepository.findWithDetailsById(id)
                .orElseThrow(() -> new ResourceNotFoundException("AuctionWinner", "id", id));
        return mapToWinnerResponse(winner);
    }

    @Transactional
    public AuctionWinnerResponse forfeitWinner(Long winnerId) {
        AuctionWinner winner = auctionWinnerRepository.findWithDetailsById(winnerId)
                .orElseThrow(() -> new ResourceNotFoundException("AuctionWinner", "id", winnerId));

        if (winner.getStatus() == WinnerStatus.CONVERTED_TO_ORDER) {
            throw new ConflictException("Cannot forfeit winner because an order has already been created");
        }
        if (winner.getStatus() == WinnerStatus.FORFEITED) {
            throw new ConflictException("Winner has already been forfeited");
        }

        winner.setStatus(WinnerStatus.FORFEITED);
        AuctionWinner saved = auctionWinnerRepository.save(winner);
        if (saved != null) {
            winner = saved;
        }
        return mapToWinnerResponse(winner);
    }

    @Transactional
    public AuctionWinnerResponse convertWinnerToOrder(Long winnerId,
                                                      String username,
                                                      boolean isAdmin,
                                                      CreateWinnerOrderRequest request) {
        AuctionWinner winner = auctionWinnerRepository.findWithDetailsById(winnerId)
                .orElseThrow(() -> new ResourceNotFoundException("AuctionWinner", "id", winnerId));

        if (!isAdmin) {
            Customer customer = winner.getCustomer();
            String ownerUsername = (customer != null && customer.getUser() != null)
                    ? customer.getUser().getUsername()
                    : null;
            if (ownerUsername == null || !ownerUsername.equals(username)) {
                throw new AccessDeniedException("You do not have permission to claim this auction win");
            }
        }

        if (winner.getStatus() != WinnerStatus.PENDING_PAYMENT || winner.getOrder() != null) {
            throw new ConflictException(
                    "Auction win cannot be converted to an order (current status: " + winner.getStatus() + ")");
        }

        String shippingAddress = (request != null && request.getShippingAddress() != null
                && !request.getShippingAddress().isBlank())
                ? request.getShippingAddress().trim()
                : buildFallbackAddress(winner.getCustomer());

        if (shippingAddress == null || shippingAddress.isBlank()) {
            throw new BadRequestException("Shipping address is required to create an order");
        }

        PaymentMethod paymentMethod = (request != null && request.getPaymentMethod() != null)
                ? request.getPaymentMethod()
                : PaymentMethod.COD;

        String note = (request != null && request.getNote() != null && !request.getNote().isBlank())
                ? request.getNote().trim()
                : "Won auction #" + winner.getAuction().getId() + ": " + winner.getAuction().getTitle();

        Order order = new Order();
        order.setOrderNumber(generateAuctionOrderNumber());
        order.setCustomer(winner.getCustomer());
        order.setTotalAmount(winner.getWinningAmount());
        order.setStatus(OrderStatus.PENDING);
        order.setShippingAddress(shippingAddress);
        order.setNote(note);

        OrderItem orderItem = new OrderItem();
        orderItem.setProduct(winner.getAuction().getProduct());
        orderItem.setQuantity(1);
        orderItem.setUnitPrice(winner.getWinningAmount());
        orderItem.setSubtotal(winner.getWinningAmount());
        order.addItem(orderItem);

        Order savedOrder = orderRepository.save(order);
        if (savedOrder != null) {
            order = savedOrder;
        }

        Payment payment = new Payment();
        payment.setOrder(order);
        payment.setPaymentMethod(paymentMethod);
        payment.setAmount(winner.getWinningAmount());
        payment.setStatus(PaymentStatus.PENDING);
        Payment savedPayment = paymentRepository.save(payment);
        if (savedPayment != null) {
            payment = savedPayment;
        }
        order.getPayments().add(payment);

        winner.setOrder(order);
        winner.setStatus(WinnerStatus.CONVERTED_TO_ORDER);
        AuctionWinner savedWinner = auctionWinnerRepository.save(winner);
        if (savedWinner != null) {
            winner = savedWinner;
        }

        return mapToWinnerResponse(winner);
    }

    private void validateAuctionRequest(AuctionRequest request) {
        if (request == null) {
            throw new BadRequestException("Auction request body is required");
        }
        if (request.getProductId() == null) {
            throw new BadRequestException("Product ID is required");
        }
        if (request.getTitle() == null || request.getTitle().isBlank()) {
            throw new BadRequestException("Auction title is required");
        }
        if (request.getStartingPrice() == null || request.getStartingPrice().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BadRequestException("Starting price must be greater than 0");
        }
        if (request.getMinIncrement() == null || request.getMinIncrement().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BadRequestException("Minimum increment must be greater than 0");
        }
        if (request.getReservePrice() != null && request.getReservePrice().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BadRequestException("Reserve price must be greater than 0");
        }
        if (request.getStartTime() == null || request.getEndTime() == null) {
            throw new BadRequestException("Start time and end time are required");
        }
        if (!request.getStartTime().isBefore(request.getEndTime())) {
            throw new BadRequestException("Auction end time must be after start time");
        }
    }

    private Customer resolveBidderCustomer(String username, boolean isAdmin, Long requestedCustomerId) {
        if (isAdmin && requestedCustomerId != null) {
            return customerRepository.findById(requestedCustomerId)
                    .orElseThrow(() -> new ResourceNotFoundException("Customer", "id", requestedCustomerId));
        }
        return customerRepository.findByUserUsername(username)
                .orElseThrow(() -> new ResourceNotFoundException("Customer profile not found for user: " + username));
    }

    private void broadcastEvent(Long auctionId, BidUpdateEvent event) {
        messagingTemplate.convertAndSend("/topic/auctions/" + auctionId, event);
        messagingTemplate.convertAndSend("/topic/auctions", event);
    }

    private String buildFallbackAddress(Customer customer) {
        if (customer == null || customer.getAddress() == null || customer.getAddress().isBlank()) {
            return null;
        }
        if (customer.getCity() != null && !customer.getCity().isBlank()) {
            return customer.getAddress().trim() + ", " + customer.getCity().trim();
        }
        return customer.getAddress().trim();
    }

    private String generateAuctionOrderNumber() {
        String timestamp = LocalDateTime.now().format(ORDER_TIME_FMT);
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase();
        return "ORD-AUC-" + timestamp + "-" + suffix;
    }

    private AuctionResponse mapToAuctionResponse(Auction auction) {
        AuctionResponse response = new AuctionResponse();
        response.setId(auction.getId());

        Product product = auction.getProduct();
        if (product != null) {
            response.setProductId(product.getId());
            response.setProductName(product.getName());
            response.setProductImage(product.getImage());
            response.setProductDescription(product.getDescription());
        }

        response.setTitle(auction.getTitle());
        response.setStartingPrice(auction.getStartingPrice());
        response.setCurrentPrice(auction.getCurrentPrice());
        response.setReservePrice(auction.getReservePrice());
        response.setMinIncrement(auction.getMinIncrement());

        long totalBids = auction.getId() != null ? bidRepository.countByAuctionId(auction.getId()) : 0L;
        BigDecimal currentPrice = auction.getCurrentPrice() != null
                ? auction.getCurrentPrice()
                : auction.getStartingPrice();
        BigDecimal nextMinBid = totalBids == 0
                ? currentPrice
                : currentPrice.add(auction.getMinIncrement());
        response.setNextMinBid(nextMinBid);

        response.setStartTime(auction.getStartTime());
        response.setEndTime(auction.getEndTime());
        response.setStatus(auction.getStatus());
        response.setTotalBids(totalBids);

        if (auction.getId() != null) {
            String highestBidderName = bidRepository
                    .findTopByAuctionIdOrderByAmountDescBidTimeAsc(auction.getId())
                    .map(b -> b.getCustomer().getFullName())
                    .orElse(null);
            response.setHighestBidderName(highestBidderName);

            String winnerName = auctionWinnerRepository
                    .findByAuctionId(auction.getId())
                    .map(w -> w.getCustomer().getFullName())
                    .orElse(null);
            response.setWinnerName(winnerName);
        }

        response.setCreatedAt(auction.getCreatedAt());
        return response;
    }

    private BidResponse mapToBidResponse(Bid bid) {
        BidResponse response = new BidResponse();
        response.setId(bid.getId());
        if (bid.getAuction() != null) {
            response.setAuctionId(bid.getAuction().getId());
            response.setAuctionTitle(bid.getAuction().getTitle());
        }
        if (bid.getCustomer() != null) {
            response.setCustomerId(bid.getCustomer().getId());
            response.setBidderName(bid.getCustomer().getFullName());
        }
        response.setAmount(bid.getAmount());
        response.setBidTime(bid.getBidTime());
        return response;
    }

    private AuctionWinnerResponse mapToWinnerResponse(AuctionWinner winner) {
        AuctionWinnerResponse response = new AuctionWinnerResponse();
        response.setId(winner.getId());

        if (winner.getAuction() != null) {
            response.setAuctionId(winner.getAuction().getId());
            response.setAuctionTitle(winner.getAuction().getTitle());
            Product product = winner.getAuction().getProduct();
            if (product != null) {
                response.setProductId(product.getId());
                response.setProductName(product.getName());
                response.setProductImage(product.getImage());
            }
        }

        if (winner.getBid() != null) {
            response.setBidId(winner.getBid().getId());
        }
        if (winner.getCustomer() != null) {
            response.setCustomerId(winner.getCustomer().getId());
            response.setWinnerName(winner.getCustomer().getFullName());
            response.setWinnerEmail(winner.getCustomer().getEmail());
        }

        response.setWinningAmount(winner.getWinningAmount());

        if (winner.getOrder() != null) {
            response.setOrderId(winner.getOrder().getId());
            response.setOrderNumber(winner.getOrder().getOrderNumber());
        }

        response.setStatus(winner.getStatus());
        response.setAwardedAt(winner.getAwardedAt());
        return response;
    }
}
