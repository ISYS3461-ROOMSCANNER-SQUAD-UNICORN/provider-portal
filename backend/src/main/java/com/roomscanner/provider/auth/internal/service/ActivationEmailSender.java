package com.roomscanner.provider.auth.internal.service;

interface ActivationEmailSender {
    void send(String email, String token);
}
