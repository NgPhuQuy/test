package com.eeasyshopping.cartservice.service;

import com.eeasyshopping.cartservice.domain.ProcessedOrderEvent;
import com.eeasyshopping.cartservice.dto.OrderPlacedEventRequest;
import com.eeasyshopping.cartservice.dto.OrderPlacedResponse;
import com.eeasyshopping.cartservice.repository.CartItemRepository;
import com.eeasyshopping.cartservice.repository.ProcessedOrderEventRepository;
import java.time.LocalDateTime;
import java.time.ZoneId;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class OrderPlacedService {

    private static final ZoneId ZONE_VN = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final String OUTCOME_COMPLETED = "COMPLETED";

    private final ProcessedOrderEventRepository processedOrderEventRepository;
    private final CartItemRepository cartItemRepository;
    private final TransactionTemplate transactionTemplate;

    public OrderPlacedService(
            ProcessedOrderEventRepository processedOrderEventRepository,
            CartItemRepository cartItemRepository,
            TransactionTemplate transactionTemplate
    ) {
        this.processedOrderEventRepository = processedOrderEventRepository;
        this.cartItemRepository = cartItemRepository;
        this.transactionTemplate = transactionTemplate;
    }

    public OrderPlacedResponse processOrderPlaced(OrderPlacedEventRequest request) {
        String orderId = request.orderId().toString();
        String userId = request.userId().toString();
        LocalDateTime now = LocalDateTime.now(ZONE_VN);

        try {
            transactionTemplate.executeWithoutResult(status -> {
                ProcessedOrderEvent event = ProcessedOrderEvent.builder()
                        .orderId(orderId)
                        .processedAt(now)
                        .outcome(OUTCOME_COMPLETED)
                        .isNew(true)
                        .build();
                processedOrderEventRepository.saveAndFlush(event);

                for (OrderPlacedEventRequest.PurchasedItemPayload item : request.purchasedItems()) {
                    cartItemRepository.softDeleteForOrderPlaced(
                            item.cartItemId().toString(),
                            item.skuId().toString(),
                            item.version(),
                            userId,
                            now
                    );
                }
            });
            return new OrderPlacedResponse(orderId, OUTCOME_COMPLETED, false);
        } catch (DataIntegrityViolationException ex) {
            return new OrderPlacedResponse(orderId, OUTCOME_COMPLETED, true);
        }
    }
}
