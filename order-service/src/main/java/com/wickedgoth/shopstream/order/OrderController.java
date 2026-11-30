package com.wickedgoth.shopstream.order;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestController
@RequestMapping("/orders")
public class OrderController {
    private final OrderService service;

    public OrderController(OrderService service) { this.service = service; }

    @PostMapping
    public ResponseEntity<OrderEntity> create(@Valid @RequestBody OrderRequest request) {
        return ResponseEntity.accepted().body(service.place(request));
    }

    @GetMapping("/{id}")
    public OrderEntity get(@PathVariable String id) { return service.find(id); }
}

@RestControllerAdvice
class OrderErrors {
    @ExceptionHandler(OrderService.OrderNotFoundException.class)
    ResponseEntity<String> notFound(OrderService.OrderNotFoundException error) {
        return ResponseEntity.status(404).body(error.getMessage());
    }
}
