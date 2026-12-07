package com.eeasyshopping.paymentservice.gateway;

import com.eeasyshopping.paymentservice.common.ApiException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class PaymentGatewayRegistry {

    private final Map<String, PaymentGateway> gateways;

    public PaymentGatewayRegistry(List<PaymentGateway> gatewayBeans) {
        Map<String, PaymentGateway> map = new LinkedHashMap<>();
        for (PaymentGateway gateway : gatewayBeans) {
            map.put(gateway.providerCode().toUpperCase(Locale.ROOT), gateway);
        }
        this.gateways = Map.copyOf(map);
    }

    public PaymentGateway getRequired(String providerCode) {
        if (providerCode == null || providerCode.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID", "Cổng thanh toán không được để trống.");
        }
        PaymentGateway gateway = gateways.get(providerCode.trim().toUpperCase(Locale.ROOT));
        if (gateway == null) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID",
                    "Cổng thanh toán không được hỗ trợ: " + providerCode
            );
        }
        return gateway;
    }

    public List<String> listProviderCodes() {
        return gateways.keySet().stream().sorted().toList();
    }
}
