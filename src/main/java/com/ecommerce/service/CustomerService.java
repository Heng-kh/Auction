package com.ecommerce.service;

import com.ecommerce.dto.CustomerRequest;
import com.ecommerce.dto.CustomerResponse;
import com.ecommerce.entity.Customer;
import com.ecommerce.entity.User;
import com.ecommerce.exception.BadRequestException;
import com.ecommerce.exception.ConflictException;
import com.ecommerce.exception.ResourceNotFoundException;
import com.ecommerce.repository.AuctionWinnerRepository;
import com.ecommerce.repository.BidRepository;
import com.ecommerce.repository.CartRepository;
import com.ecommerce.repository.CustomerRepository;
import com.ecommerce.repository.OrderRepository;
import com.ecommerce.repository.UserRepository;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class CustomerService {

    private final CustomerRepository customerRepository;
    private final UserRepository userRepository;
    private final OrderRepository orderRepository;
    private final BidRepository bidRepository;
    private final AuctionWinnerRepository auctionWinnerRepository;
    private final CartRepository cartRepository;

    public CustomerService(CustomerRepository customerRepository,
                           UserRepository userRepository,
                           OrderRepository orderRepository,
                           BidRepository bidRepository,
                           AuctionWinnerRepository auctionWinnerRepository,
                           CartRepository cartRepository) {
        this.customerRepository = customerRepository;
        this.userRepository = userRepository;
        this.orderRepository = orderRepository;
        this.bidRepository = bidRepository;
        this.auctionWinnerRepository = auctionWinnerRepository;
        this.cartRepository = cartRepository;
    }

    @Transactional(readOnly = true)
    public List<CustomerResponse> getAllCustomers() {
        return customerRepository.findAllByOrderByCreatedAtDesc()
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<CustomerResponse> searchCustomers(String keyword) {
        String normalizedKeyword = trimToNull(keyword);
        if (normalizedKeyword == null) {
            return getAllCustomers();
        }
        return customerRepository.searchCustomers(
                        normalizedKeyword,
                        Pageable.unpaged(Sort.by(Sort.Direction.DESC, "createdAt")))
                .getContent()
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public CustomerResponse getCustomerById(Long id) {
        Customer customer = findCustomerOrThrow(id);
        return toResponse(customer);
    }

    @Transactional(readOnly = true)
    public CustomerResponse getCustomerByUsername(String username) {
        Customer customer = customerRepository.findByUserUsername(username)
                .orElseThrow(() -> new ResourceNotFoundException("Customer", "username", username));
        return toResponse(customer);
    }

    @Transactional
    public CustomerResponse createCustomer(CustomerRequest request) {
        String fullName = requireNonBlank(request.getFullName(), "Full name is required.");
        String email = requireNonBlank(request.getEmail(), "Email is required.");
        if (customerRepository.existsByEmailIgnoreCase(email)) {
            throw new ConflictException("Customer already exists with email: " + email);
        }

        User linkedUser = resolveLinkedUser(request.getUserId(), null);

        Customer customer = new Customer();
        customer.setUser(linkedUser);
        customer.setFullName(fullName);
        customer.setEmail(email);
        customer.setPhone(trimToNull(request.getPhone()));
        customer.setAddress(trimToNull(request.getAddress()));
        customer.setCity(trimToNull(request.getCity()));

        Customer saved = customerRepository.save(customer);
        return toResponse(saved);
    }

    @Transactional
    public CustomerResponse updateCustomer(Long id, CustomerRequest request) {
        Customer customer = findCustomerOrThrow(id);
        String fullName = requireNonBlank(request.getFullName(), "Full name is required.");
        String email = requireNonBlank(request.getEmail(), "Email is required.");
        if (customerRepository.existsByEmailIgnoreCaseAndIdNot(email, id)) {
            throw new ConflictException("Customer already exists with email: " + email);
        }

        if (request.getUserId() != null) {
            User linkedUser = resolveLinkedUser(request.getUserId(), id);
            customer.setUser(linkedUser);
        }

        customer.setFullName(fullName);
        customer.setEmail(email);
        customer.setPhone(trimToNull(request.getPhone()));
        customer.setAddress(trimToNull(request.getAddress()));
        customer.setCity(trimToNull(request.getCity()));

        Customer saved = customerRepository.save(customer);
        return toResponse(saved);
    }

    @Transactional
    public void deleteCustomer(Long id) {
        Customer customer = findCustomerOrThrow(id);

        if (orderRepository.countByCustomerId(id) > 0) {
            throw new ConflictException("Cannot delete customer '" + customer.getFullName()
                    + "' because they have existing orders.");
        }
        if (!bidRepository.findByCustomerIdOrderByBidTimeDesc(id).isEmpty()) {
            throw new ConflictException("Cannot delete customer '" + customer.getFullName()
                    + "' because they have placed auction bids.");
        }
        if (!auctionWinnerRepository.findByCustomerIdOrderByAwardedAtDesc(id).isEmpty()) {
            throw new ConflictException("Cannot delete customer '" + customer.getFullName()
                    + "' because they have auction winner records.");
        }

        cartRepository.findByCustomerId(id).ifPresent(cart -> {
            cartRepository.delete(cart);
            cartRepository.flush();
        });

        customerRepository.delete(customer);
    }

    public CustomerResponse toResponse(Customer customer) {
        CustomerResponse response = new CustomerResponse();
        response.setId(customer.getId());
        if (customer.getUser() != null) {
            response.setUserId(customer.getUser().getId());
            response.setUsername(customer.getUser().getUsername());
        }
        response.setFullName(customer.getFullName());
        response.setEmail(customer.getEmail());
        response.setPhone(customer.getPhone());
        response.setAddress(customer.getAddress());
        response.setCity(customer.getCity());
        response.setCreatedAt(customer.getCreatedAt());
        return response;
    }

    private Customer findCustomerOrThrow(Long id) {
        return customerRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Customer", "id", id));
    }

    private User resolveLinkedUser(Long userId, Long currentCustomerId) {
        if (userId == null) {
            return null;
        }
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", userId));
        customerRepository.findByUserId(userId).ifPresent(existing -> {
            if (currentCustomerId == null || !existing.getId().equals(currentCustomerId)) {
                throw new ConflictException("User ID " + userId + " is already linked to another customer.");
            }
        });
        return user;
    }

    private String requireNonBlank(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new BadRequestException(message);
        }
        return value.trim();
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
