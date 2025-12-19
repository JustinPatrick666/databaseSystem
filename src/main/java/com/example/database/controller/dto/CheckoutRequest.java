package com.example.database.controller.dto;

import java.util.List;

public class CheckoutRequest {
    private String userId;
    private List<OrderItemRequest> items;
    private String paymentMethod; // alipay, wechat, credit_card (simulated)

    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }
    public List<OrderItemRequest> getItems() { return items; }
    public void setItems(List<OrderItemRequest> items) { this.items = items; }
    public String getPaymentMethod() { return paymentMethod; }
    public void setPaymentMethod(String paymentMethod) { this.paymentMethod = paymentMethod; }
}

