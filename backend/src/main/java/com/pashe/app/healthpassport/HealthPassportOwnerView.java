package com.pashe.app.healthpassport;

public record HealthPassportOwnerView(HealthPassport passport, boolean tokenActive, String token) {}
