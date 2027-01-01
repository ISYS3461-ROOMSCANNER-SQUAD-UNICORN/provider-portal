package com.roomscanner.provider.auth;

public interface AuthApi {
    void register(RegisterAccountRequest request);

    void activate(ActivationRequest request);

    void resendActivation(ActivationResendRequest request);

    LoginResponse login(LoginRequest request);
}
