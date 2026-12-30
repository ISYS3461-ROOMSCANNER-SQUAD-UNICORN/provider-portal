package com.roomscanner.provider.auth;

public record LoginResponse(String accessToken, int expiresIn, String tokenType, String accountId) {}
