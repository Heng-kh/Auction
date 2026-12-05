package com.ecommerce.bootstrap;

import com.ecommerce.entity.Auction;
import com.ecommerce.entity.AuctionStatus;
import com.ecommerce.entity.AuctionWinner;
import com.ecommerce.entity.Bid;
import com.ecommerce.entity.Cart;
import com.ecommerce.entity.Category;
import com.ecommerce.entity.Customer;
import com.ecommerce.entity.Order;
import com.ecommerce.entity.OrderItem;
import com.ecommerce.entity.OrderStatus;
import com.ecommerce.entity.Payment;
import com.ecommerce.entity.PaymentMethod;
import com.ecommerce.entity.PaymentStatus;
import com.ecommerce.entity.Product;
import com.ecommerce.entity.Role;
import com.ecommerce.entity.User;
import com.ecommerce.entity.WinnerStatus;
import com.ecommerce.repository.AuctionRepository;
import com.ecommerce.repository.AuctionWinnerRepository;
import com.ecommerce.repository.BidRepository;
import com.ecommerce.repository.CartRepository;
import com.ecommerce.repository.CategoryRepository;
import com.ecommerce.repository.CustomerRepository;
import com.ecommerce.repository.OrderRepository;
import com.ecommerce.repository.PaymentRepository;
import com.ecommerce.repository.ProductRepository;
import com.ecommerce.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Component
public class DataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private final UserRepository userRepository;
    private final CustomerRepository customerRepository;
    private final CartRepository cartRepository;
    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;
    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final AuctionRepository auctionRepository;
    private final BidRepository bidRepository;
    private final AuctionWinnerRepository auctionWinnerRepository;
    private final PasswordEncoder passwordEncoder;

    public DataSeeder(UserRepository userRepository,
                      CustomerRepository customerRepository,
                      CartRepository cartRepository,
                      CategoryRepository categoryRepository,
                      ProductRepository productRepository,
                      OrderRepository orderRepository,
                      PaymentRepository paymentRepository,
                      AuctionRepository auctionRepository,
                      BidRepository bidRepository,
                      AuctionWinnerRepository auctionWinnerRepository,
                      PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.customerRepository = customerRepository;
        this.cartRepository = cartRepository;
        this.categoryRepository = categoryRepository;
        this.productRepository = productRepository;
        this.orderRepository = orderRepository;
        this.paymentRepository = paymentRepository;
        this.auctionRepository = auctionRepository;
        this.bidRepository = bidRepository;
        this.auctionWinnerRepository = auctionWinnerRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (userRepository.count() > 0) {
            return;
        }

        log.info("Seeding initial JavaEcommerce database records...");
        LocalDateTime now = LocalDateTime.now();

        // 1. Seed Users, Customers, and Carts
        User adminUser = userRepository.save(new User(
                "admin",
                "admin@ecommerce.com",
                passwordEncoder.encode("admin123"),
                "System Administrator",
                Role.ROLE_ADMIN
        ));
        User customerUser1 = userRepository.save(new User(
                "customer1",
                "customer1@ecommerce.com",
                passwordEncoder.encode("customer123"),
                "Alice Johnson",
                Role.ROLE_CUSTOMER
        ));
        User customerUser2 = userRepository.save(new User(
                "customer2",
                "customer2@ecommerce.com",
                passwordEncoder.encode("customer123"),
                "Bob Williams",
                Role.ROLE_CUSTOMER
        ));

        Customer adminCustomer = customerRepository.save(new Customer(
                adminUser,
                "System Administrator",
                "admin@ecommerce.com",
                "+1-555-0100",
                "100 Admin Plaza",
                "New York"
        ));
        Customer customer1 = customerRepository.save(new Customer(
                customerUser1,
                "Alice Johnson",
                "customer1@ecommerce.com",
                "+1-555-0101",
                "742 Evergreen Terrace",
                "San Francisco"
        ));
        Customer customer2 = customerRepository.save(new Customer(
                customerUser2,
                "Bob Williams",
                "customer2@ecommerce.com",
                "+1-555-0102",
                "221B Baker Street",
                "Seattle"
        ));

        cartRepository.save(new Cart(adminCustomer));
        cartRepository.save(new Cart(customer1));
        cartRepository.save(new Cart(customer2));

        // 2. Seed 5 Categories
        Category smartphones = categoryRepository.save(new Category(
                "Smartphones",
                "Flagship mobile phones and 5G smart devices",
                "/images/phone-pro.svg",
                Boolean.TRUE
        ));
        Category laptops = categoryRepository.save(new Category(
                "Laptops",
                "High-performance laptops, ultrabooks, and creator tablets",
                "/images/laptop-pro.svg",
                Boolean.TRUE
        ));
        Category audio = categoryRepository.save(new Category(
                "Audio",
                "Noise-cancelling headphones and spatial smart speakers",
                "/images/headphones.svg",
                Boolean.TRUE
        ));
        Category wearables = categoryRepository.save(new Category(
                "Wearables",
                "Smartwatches, fitness trackers, and sports wearables",
                "/images/smartwatch.svg",
                Boolean.TRUE
        ));
        Category accessories = categoryRepository.save(new Category(
                "Accessories",
                "Mechanical keyboards, chargers, and desk essentials",
                "/images/keyboard.svg",
                Boolean.TRUE
        ));

        // 3. Seed 10 Products
        Product iphone16ProMax = productRepository.save(new Product(
                "iPhone 16 Pro Max",
                "Flagship titanium smartphone with A18 Pro chip, 48MP ProRAW camera system, and 6.9-inch Super Retina XDR display.",
                new BigDecimal("1199.00"),
                25,
                "/images/phone-pro.svg",
                smartphones,
                Boolean.TRUE
        ));
        Product galaxyS25 = productRepository.save(new Product(
                "Samsung Galaxy Phone S25",
                "Next-gen Android flagship phone with Galaxy AI, Dynamic AMOLED 2X display, and pro-grade nightography camera.",
                new BigDecimal("999.00"),
                30,
                "/images/phone-galaxy.svg",
                smartphones,
                Boolean.TRUE
        ));
        Product macbookPro = productRepository.save(new Product(
                "MacBook Pro 16 M4",
                "High-performance creator laptop powered by Apple M4 Pro, Liquid Retina XDR screen, and 22-hour battery life.",
                new BigDecimal("2499.00"),
                12,
                "/images/laptop-pro.svg",
                laptops,
                Boolean.TRUE
        ));
        productRepository.save(new Product(
                "ProArt Creator Tablet 13",
                "Ultra-slim 2-in-1 OLED tablet laptop with stylus support and studio-grade color calibration.",
                new BigDecimal("1099.00"),
                4,
                "/images/tablet.svg",
                laptops,
                Boolean.TRUE
        ));
        Product ancHeadphones = productRepository.save(new Product(
                "StudioMaster ANC Headphones",
                "Wireless over-ear headphones featuring adaptive noise cancellation, lossless USB-C audio, and 40-hour playback.",
                new BigDecimal("349.00"),
                40,
                "/images/headphones.svg",
                audio,
                Boolean.TRUE
        ));
        productRepository.save(new Product(
                "AcousticPulse Smart Speaker",
                "360-degree spatial audio Wi-Fi and Bluetooth smart speaker with deep bass woofer.",
                new BigDecimal("199.00"),
                28,
                "/images/speaker.svg",
                audio,
                Boolean.TRUE
        ));
        Product apexWatch = productRepository.save(new Product(
                "Apex Watch Ultra Titanium",
                "Rugged multisport GPS smartwatch with sapphire crystal display, dual-frequency tracking, and ECG sensor.",
                new BigDecimal("599.00"),
                18,
                "/images/smartwatch.svg",
                wearables,
                Boolean.TRUE
        ));
        productRepository.save(new Product(
                "FitTrack Pulse Smartwatch",
                "Lightweight daily fitness smartwatch with continuous heart-rate monitoring, sleep coaching, and 10-day battery.",
                new BigDecimal("249.00"),
                35,
                "/images/smartwatch.svg",
                wearables,
                Boolean.TRUE
        ));
        Product mechKeyboard = productRepository.save(new Product(
                "KeyChron Pro Mechanical Keyboard",
                "Hot-swappable wireless mechanical keyboard with CNC aluminum frame and double-shot PBT keycaps.",
                new BigDecimal("169.00"),
                3,
                "/images/keyboard.svg",
                accessories,
                Boolean.TRUE
        ));
        productRepository.save(new Product(
                "MagSafe Duo Wireless Charger",
                "Compact 15W fast wireless charging pad compatible with smartphones, earbuds, and wearables.",
                new BigDecimal("89.00"),
                50,
                "/images/placeholder.svg",
                accessories,
                Boolean.TRUE
        ));

        // 4. Seed 2 Sample Orders (1 DELIVERED + COMPLETED, 1 PENDING + PENDING)
        Order deliveredOrder = new Order();
        deliveredOrder.setOrderNumber("ORD-2026-0001");
        deliveredOrder.setCustomer(customer1);
        deliveredOrder.setStatus(OrderStatus.DELIVERED);
        deliveredOrder.setShippingAddress("742 Evergreen Terrace, San Francisco");
        deliveredOrder.setNote("Leave package at front desk");
        deliveredOrder.setCreatedAt(now.minusDays(1));
        deliveredOrder.setUpdatedAt(now.minusDays(1));

        OrderItem item1 = new OrderItem(
                deliveredOrder,
                ancHeadphones,
                1,
                ancHeadphones.getPrice(),
                ancHeadphones.getPrice()
        );
        OrderItem item2 = new OrderItem(
                deliveredOrder,
                mechKeyboard,
                1,
                mechKeyboard.getPrice(),
                mechKeyboard.getPrice()
        );
        deliveredOrder.addItem(item1);
        deliveredOrder.addItem(item2);
        BigDecimal deliveredTotal = ancHeadphones.getPrice().add(mechKeyboard.getPrice());
        deliveredOrder.setTotalAmount(deliveredTotal);
        deliveredOrder = orderRepository.save(deliveredOrder);

        Payment completedPayment = new Payment();
        completedPayment.setOrder(deliveredOrder);
        completedPayment.setPaymentMethod(PaymentMethod.CREDIT_CARD);
        completedPayment.setAmount(deliveredTotal);
        completedPayment.setStatus(PaymentStatus.COMPLETED);
        completedPayment.setTransactionRef("TXN-SEED-1001");
        completedPayment.setPaidAt(now.minusDays(1));
        paymentRepository.save(completedPayment);

        Order pendingOrder = new Order();
        pendingOrder.setOrderNumber("ORD-2026-0002");
        pendingOrder.setCustomer(customer2);
        pendingOrder.setStatus(OrderStatus.PENDING);
        pendingOrder.setShippingAddress("221B Baker Street, Seattle");
        pendingOrder.setNote("Call upon arrival");
        pendingOrder.setCreatedAt(now);
        pendingOrder.setUpdatedAt(now);

        OrderItem item3 = new OrderItem(
                pendingOrder,
                galaxyS25,
                1,
                galaxyS25.getPrice(),
                galaxyS25.getPrice()
        );
        pendingOrder.addItem(item3);
        pendingOrder.setTotalAmount(galaxyS25.getPrice());
        pendingOrder = orderRepository.save(pendingOrder);

        Payment pendingPayment = new Payment();
        pendingPayment.setOrder(pendingOrder);
        pendingPayment.setPaymentMethod(PaymentMethod.COD);
        pendingPayment.setAmount(galaxyS25.getPrice());
        pendingPayment.setStatus(PaymentStatus.PENDING);
        paymentRepository.save(pendingPayment);

        // 5. Seed 3 Auctions (2 ACTIVE ending in +2h and +24h, 1 ENDED with PENDING_PAYMENT winner for customer1)
        Auction activeAuction2h = new Auction();
        activeAuction2h.setProduct(macbookPro);
        activeAuction2h.setTitle("MacBook Pro 16 M4 — Flash Auction");
        activeAuction2h.setStartingPrice(new BigDecimal("1500.00"));
        activeAuction2h.setCurrentPrice(new BigDecimal("1750.00"));
        activeAuction2h.setReservePrice(new BigDecimal("1700.00"));
        activeAuction2h.setMinIncrement(new BigDecimal("50.00"));
        activeAuction2h.setStartTime(now.minusHours(4));
        activeAuction2h.setEndTime(now.plusHours(2));
        activeAuction2h.setStatus(AuctionStatus.ACTIVE);
        activeAuction2h = auctionRepository.save(activeAuction2h);

        bidRepository.saveAll(List.of(
                new Bid(activeAuction2h, customer1, new BigDecimal("1500.00"), now.minusHours(3)),
                new Bid(activeAuction2h, customer2, new BigDecimal("1600.00"), now.minusHours(2)),
                new Bid(activeAuction2h, customer1, new BigDecimal("1750.00"), now.minusMinutes(30))
        ));

        Auction activeAuction24h = new Auction();
        activeAuction24h.setProduct(iphone16ProMax);
        activeAuction24h.setTitle("iPhone 16 Pro Max — 24h Live Auction");
        activeAuction24h.setStartingPrice(new BigDecimal("800.00"));
        activeAuction24h.setCurrentPrice(new BigDecimal("900.00"));
        activeAuction24h.setReservePrice(new BigDecimal("900.00"));
        activeAuction24h.setMinIncrement(new BigDecimal("25.00"));
        activeAuction24h.setStartTime(now.minusHours(1));
        activeAuction24h.setEndTime(now.plusHours(24));
        activeAuction24h.setStatus(AuctionStatus.ACTIVE);
        activeAuction24h = auctionRepository.save(activeAuction24h);

        bidRepository.saveAll(List.of(
                new Bid(activeAuction24h, customer2, new BigDecimal("800.00"), now.minusMinutes(45)),
                new Bid(activeAuction24h, customer1, new BigDecimal("850.00"), now.minusMinutes(25)),
                new Bid(activeAuction24h, customer2, new BigDecimal("900.00"), now.minusMinutes(10))
        ));

        Auction endedAuction = new Auction();
        endedAuction.setProduct(apexWatch);
        endedAuction.setTitle("Apex Watch Ultra Titanium — Weekend Auction");
        endedAuction.setStartingPrice(new BigDecimal("300.00"));
        endedAuction.setCurrentPrice(new BigDecimal("450.00"));
        endedAuction.setReservePrice(new BigDecimal("400.00"));
        endedAuction.setMinIncrement(new BigDecimal("20.00"));
        endedAuction.setStartTime(now.minusDays(2));
        endedAuction.setEndTime(now.minusHours(2));
        endedAuction.setStatus(AuctionStatus.ENDED);
        endedAuction = auctionRepository.save(endedAuction);

        bidRepository.save(new Bid(endedAuction, customer2, new BigDecimal("350.00"), now.minusHours(12)));
        Bid winningBid = bidRepository.save(
                new Bid(endedAuction, customer1, new BigDecimal("450.00"), now.minusHours(4))
        );

        AuctionWinner auctionWinner = new AuctionWinner();
        auctionWinner.setAuction(endedAuction);
        auctionWinner.setBid(winningBid);
        auctionWinner.setCustomer(customer1);
        auctionWinner.setWinningAmount(winningBid.getAmount());
        auctionWinner.setStatus(WinnerStatus.PENDING_PAYMENT);
        auctionWinner.setAwardedAt(now.minusHours(2));
        auctionWinnerRepository.save(auctionWinner);

        log.info("DataSeeder completed: 3 users, 5 categories, 10 products, 2 orders, 3 auctions.");
    }
}
