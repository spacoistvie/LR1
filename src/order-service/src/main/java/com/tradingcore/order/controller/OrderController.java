package com.tradingcore.order.controller;

import com.tradingcore.order.model.ApiUuid;
import com.tradingcore.order.model.CreateOrderRequest;
import com.tradingcore.order.model.OrderResponse;
import com.tradingcore.order.service.OrderService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping
    public ResponseEntity<OrderResponse> createOrder(@Valid @RequestBody CreateOrderRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        return ResponseEntity.status(HttpStatus.CREATED).body(orderService.createOrder(request, idempotencyKey));
    }

    @GetMapping("/{orderId}")
    public ResponseEntity<OrderResponse> getOrder(@PathVariable String orderId) {
        return ResponseEntity.ok(orderService.getOrder(ApiUuid.parse(orderId)));
    }

    @GetMapping
    public ResponseEntity<List<OrderResponse>> getOrdersByAccount(@RequestParam String accountId) {
        return ResponseEntity.ok(orderService.getOrdersByAccount(ApiUuid.parse(accountId)));
    }
}
