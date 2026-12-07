package com.eeasyshopping.shopservice.controller;

import com.eeasyshopping.shopservice.dto.CreateReservationRequest;
import com.eeasyshopping.shopservice.dto.ReservationActionResponse;
import com.eeasyshopping.shopservice.dto.ReservationResponse;
import com.eeasyshopping.shopservice.dto.SkuBatchGetRequest;
import com.eeasyshopping.shopservice.dto.SkuBatchGetResponse;
import com.eeasyshopping.shopservice.service.InventoryReservationService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class InventoryIntegrationController {

    private final InventoryReservationService reservationService;

    public InventoryIntegrationController(InventoryReservationService reservationService) {
        this.reservationService = reservationService;
    }

    @PostMapping("/skus/batch-get")
    public ResponseEntity<SkuBatchGetResponse> batchGetSkus(@Valid @RequestBody SkuBatchGetRequest request) {
        return ResponseEntity.ok(reservationService.batchGetSkus(request));
    }

    @PostMapping("/inventory/reservations")
    public ResponseEntity<ReservationResponse> reserve(@Valid @RequestBody CreateReservationRequest request) {
        return ResponseEntity.ok(reservationService.reserve(request));
    }

    @PostMapping("/inventory/reservations/{idempotencyKey}/commit")
    public ResponseEntity<ReservationActionResponse> commit(@PathVariable String idempotencyKey) {
        return ResponseEntity.ok(reservationService.commit(idempotencyKey));
    }

    @PostMapping("/inventory/reservations/{idempotencyKey}/release")
    public ResponseEntity<ReservationActionResponse> release(@PathVariable String idempotencyKey) {
        return ResponseEntity.ok(reservationService.release(idempotencyKey));
    }

    @PostMapping("/inventory/reservations/{idempotencyKey}/restock")
    public ResponseEntity<ReservationActionResponse> restock(@PathVariable String idempotencyKey) {
        return ResponseEntity.ok(reservationService.restock(idempotencyKey));
    }
}
