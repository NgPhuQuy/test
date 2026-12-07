package com.eeasyshopping.paymentservice.controller;

import com.eeasyshopping.paymentservice.dto.VnPayIpnResponse;
import com.eeasyshopping.paymentservice.dto.VnPayReturnResponse;
import com.eeasyshopping.paymentservice.service.PaymentService;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/public/payments/vnpay")
public class VnPayCallbackController {

    private final PaymentService paymentService;

    public VnPayCallbackController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @GetMapping("/return")
    public ResponseEntity<VnPayReturnResponse> handleReturn(@RequestParam Map<String, String> params) {
        return ResponseEntity.ok(paymentService.handleVnPayReturn(params));
    }

    @GetMapping("/ipn")
    public ResponseEntity<VnPayIpnResponse> handleIpn(@RequestParam Map<String, String> params) {
        return ResponseEntity.ok(paymentService.handleVnPayIpn(params));
    }
}
