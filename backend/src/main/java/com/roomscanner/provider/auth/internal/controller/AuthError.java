package com.roomscanner.provider.auth.internal.controller;

import java.util.List;

record AuthError(String code, String message, String correlationId, List<AuthErrorDetail> details) {}

record AuthErrorDetail(String field, String message) {}
