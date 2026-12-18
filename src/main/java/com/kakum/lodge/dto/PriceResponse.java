package com.kakum.lodge.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record PriceResponse(String currency, List<Night> nights, BigDecimal total) {

    public record Night(LocalDate date, BigDecimal rate) {
    }
}
