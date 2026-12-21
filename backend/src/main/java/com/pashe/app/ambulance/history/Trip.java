package com.pashe.app.ambulance.history;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

record Trip(UUID id, Instant completed, BigDecimal distance, BigDecimal base,
            BigDecimal rate, BigDecimal charge, BigDecimal total, String currency, Integer rating) {}
