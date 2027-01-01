package com.roomscanner.provider;

import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestInfrastructure.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class AuthApiTests {
    private static final String REGISTER_BODY = """
            {
              "email": "FrontDesk@example.com",
              "phone": "+16502530000",
              "countryOfResidence": "US",
              "companyName": "Harbor Mist Hotel",
              "address": "221 W 44th St, New York, NY 10036",
              "password": "Harbor12!",
              "repeatPassword": "Harbor12!"
            }
            """;
    private static final Pattern ACTIVATION_URL = Pattern.compile("/activate\\?token=([A-Za-z0-9_-]+)");

    @Autowired MockMvc mvc;
    @Autowired @Qualifier("mainJdbcTemplate") JdbcTemplate main;
    @Autowired @Qualifier("loginRedisTemplate") StringRedisTemplate loginRedis;
    @MockitoBean JavaMailSender mailSender;

    @BeforeEach
    void clearAccountsAndMail() {
        main.update("DELETE FROM provider_account");
        loginRedis.getConnectionFactory().getConnection().serverCommands().flushDb();
        reset(mailSender);
    }

    @Test
    void registrationStoresNormalizedAccountAndSendsHashedTwentyFourHourActivation() throws Exception {
        register();

        assertThat(main.queryForObject("SELECT email FROM provider_account", String.class))
                .isEqualTo("frontdesk@example.com");
        assertThat(main.queryForObject("SELECT phone FROM provider_account", String.class))
                .isEqualTo("+16502530000");
        assertThat(main.queryForObject("SELECT status FROM provider_account", String.class))
                .isEqualTo("PENDING_ACTIVATION");
        assertThat(main.queryForObject("SELECT password_hash FROM provider_account", String.class))
                .isNotEqualTo("Harbor12!");
        assertThat(main.queryForObject(
                "SELECT ABS(EXTRACT(EPOCH FROM (activation_expires_at - created_at)) - 86400) < 2 FROM provider_account",
                Boolean.class)).isTrue();

        SimpleMailMessage message = sentMail();
        assertThat(message.getTo()).containsExactly("frontdesk@example.com");
        String token = tokenFrom(message);
        String storedHash = main.queryForObject("SELECT activation_token_hash FROM provider_account", String.class);
        assertThat(storedHash).hasSize(64).isNotEqualTo(token);
        assertThat(message.getText()).contains("within 24 hours");
    }

    @Test
    void activationIsOneTimeAndClearsTheActivationFields() throws Exception {
        String token = register();

        mvc.perform(post("/api/v1/accounts/activations").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + token + "\"}"))
                .andExpect(status().isNoContent());
        assertThat(main.queryForObject("SELECT status FROM provider_account", String.class)).isEqualTo("ACTIVE");
        assertThat(main.queryForObject("SELECT activation_token_hash IS NULL FROM provider_account", Boolean.class)).isTrue();
        assertThat(main.queryForObject("SELECT activation_expires_at IS NULL FROM provider_account", Boolean.class)).isTrue();

        mvc.perform(post("/api/v1/accounts/activations").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + token + "\"}"))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.details[0].field").value("token"));
    }

    @Test
    void resendFromExpiredLinkRotatesTheTokenAndInvalidatesTheOldLink() throws Exception {
        String oldToken = register();
        main.update("UPDATE provider_account SET activation_expires_at = CURRENT_TIMESTAMP - INTERVAL '1 second'");

        mvc.perform(post("/api/v1/accounts/activation-resends").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"activationToken\":\"" + oldToken + "\"}"))
                .andExpect(status().isAccepted());

        var messages = org.mockito.ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, times(2)).send(messages.capture());
        String newToken = tokenFrom(messages.getAllValues().get(1));
        assertThat(newToken).isNotEqualTo(oldToken);
        mvc.perform(post("/api/v1/accounts/activations").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + oldToken + "\"}"))
                .andExpect(status().isGone());
        mvc.perform(post("/api/v1/accounts/activations").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + newToken + "\"}"))
                .andExpect(status().isNoContent());
    }

    @Test
    void emailOrPhoneLogsInForFifteenMinutes() throws Exception {
        activeAccountToken("frontdesk@example.com", "+16502530000");

        mvc.perform(login("FrontDesk@example.com", "Harbor12!"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isString())
                .andExpect(jsonPath("$.expiresIn").value(900));
        mvc.perform(login("+16502530000", "Harbor12!")).andExpect(status().isOk());
    }

    @Test
    void fiveWrongPasswordsWithinSixtySecondsLockTheAccountForFifteenMinutes() throws Exception {
        activeAccountToken("frontdesk@example.com", "+16502530000");

        String id = main.queryForObject("SELECT id FROM provider_account", String.class);

        for (int attempt = 1; attempt <= 4; attempt++) {
            mvc.perform(login("frontdesk@example.com", "Wrong12!"))
                    .andExpect(jsonPath("$.code").value("AUTHENTICATION_FAILED"));
        }
        assertThat(loginRedis.getExpire("login-fail:" + id)).isBetween(1L, 60L);
        mvc.perform(login("frontdesk@example.com", "Wrong12!")).andExpect(jsonPath("$.code").value("ACCOUNT_LOCKED"));
        assertThat(loginRedis.getExpire("lockout:" + id)).isBetween(840L, 900L);
        mvc.perform(login("+16502530000", "Harbor12!"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ACCOUNT_LOCKED"))
                .andExpect(jsonPath("$.message").value("Too many attempts. Try again in 15 minutes."));
    }

    @Test
    void aGoodLoginForgetsEarlierWrongPasswords() throws Exception {
        activeAccountToken("frontdesk@example.com", "+16502530000");

        for (int round = 0; round < 2; round++) {
            for (int attempt = 0; attempt < 4; attempt++) mvc.perform(login("frontdesk@example.com", "Wrong12!"));
            mvc.perform(login("frontdesk@example.com", "Harbor12!")).andExpect(status().isOk());
        }
    }

    @Test
    void loginSaysUnavailableWhenRedisFails() throws Exception {
        activeAccountToken("frontdesk@example.com", "+16502530000");
        String id = main.queryForObject("SELECT id FROM provider_account", String.class);
        loginRedis.opsForValue().set("login-fail:" + id, "not a list"); // makes Redis answer with an error

        mvc.perform(login("frontdesk@example.com", "Wrong12!"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("AUTH_UNAVAILABLE"));
    }

    @Test
    void anAccountNobodyActivatedDoesNotBlockItsPhone() throws Exception {
        register();
        String fixedTypo = REGISTER_BODY.replace("FrontDesk@example.com", "frontdesk2@example.com");
        mvc.perform(post("/api/v1/accounts/registrations").contentType(MediaType.APPLICATION_JSON).content(fixedTypo))
                .andExpect(status().isAccepted());
        assertThat(main.queryForList("SELECT email FROM provider_account", String.class))
                .containsExactly("frontdesk2@example.com");

        main.update("UPDATE provider_account SET status = 'ACTIVE', activation_token_hash = NULL, activation_expires_at = NULL");
        mvc.perform(post("/api/v1/accounts/registrations").contentType(MediaType.APPLICATION_JSON).content(REGISTER_BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details[0].field").value("phone"));
    }

    @Test
    void anExpiredRegistrationCanBeMadeAgain() throws Exception {
        register();
        main.update("UPDATE provider_account SET activation_expires_at = CURRENT_TIMESTAMP - INTERVAL '1 second'");
        mvc.perform(post("/api/v1/accounts/registrations").contentType(MediaType.APPLICATION_JSON).content(REGISTER_BODY))
                .andExpect(status().isAccepted());
        assertThat(main.queryForObject("SELECT count(*) FROM provider_account", Integer.class)).isEqualTo(1);
    }

    @Test
    void twoRegistrationsAtOnceMakeOneAccount() throws Exception {
        try (var threads = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var call = (java.util.concurrent.Callable<Integer>) () -> mvc.perform(post("/api/v1/accounts/registrations")
                    .contentType(MediaType.APPLICATION_JSON).content(REGISTER_BODY)).andReturn().getResponse().getStatus();
            var replies = threads.invokeAll(java.util.List.of(call, call));
            assertThat(java.util.List.of(replies.get(0).get(), replies.get(1).get())).containsExactlyInAnyOrder(202, 400);
        }
    }

    @Test
    void resendWaitsAMinuteBetweenEmails() throws Exception {
        register();
        mvc.perform(post("/api/v1/accounts/activation-resends").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"frontdesk@example.com\"}"))
                .andExpect(status().isAccepted());
        verify(mailSender, times(1)).send(org.mockito.ArgumentMatchers.any(SimpleMailMessage.class));
    }

    @Test
    void registeringAgainWorksAfterTheEmailFailed() throws Exception {
        doThrow(new MailSendException("down")).doNothing().when(mailSender).send(any(SimpleMailMessage.class));
        var registration = post("/api/v1/accounts/registrations").contentType(MediaType.APPLICATION_JSON).content(REGISTER_BODY);

        mvc.perform(registration).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("EMAIL_UNAVAILABLE"));
        assertThat(main.queryForObject("SELECT count(*) FROM provider_account", Integer.class)).isZero();
        mvc.perform(registration).andExpect(status().isAccepted());
    }

    @Test
    void resendingFromTheSameLinkWorksAfterTheEmailFailed() throws Exception {
        String oldToken = register();
        main.update("UPDATE provider_account SET activation_expires_at = CURRENT_TIMESTAMP - INTERVAL '1 second'");
        doThrow(new MailSendException("down")).doNothing().when(mailSender).send(any(SimpleMailMessage.class));
        var resend = post("/api/v1/accounts/activation-resends").contentType(MediaType.APPLICATION_JSON)
                .content("{\"activationToken\":\"" + oldToken + "\"}");

        mvc.perform(resend).andExpect(status().isServiceUnavailable());
        mvc.perform(resend).andExpect(status().isAccepted());
        verify(mailSender, times(3)).send(any(SimpleMailMessage.class)); // register, failed resend, good resend
    }

    @Test
    void duplicateEmailAndInvalidPasswordErrorsNameTheirFields() throws Exception {
        register();
        mvc.perform(post("/api/v1/accounts/registrations").contentType(MediaType.APPLICATION_JSON)
                        .content(REGISTER_BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details[0].field").value("email"));

        mvc.perform(post("/api/v1/accounts/registrations").contentType(MediaType.APPLICATION_JSON)
                        .content(REGISTER_BODY.replace("Harbor12!", "password1")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details[0].field").value("password"));

        mvc.perform(post("/api/v1/accounts/registrations").contentType(MediaType.APPLICATION_JSON)
                        .content(REGISTER_BODY.replace("FrontDesk@example.com", "phone@example.com")
                                .replace("+16502530000", "+999123")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details[0].field").value("phone"));

        mvc.perform(post("/api/v1/accounts/registrations").contentType(MediaType.APPLICATION_JSON)
                        .content(REGISTER_BODY.replace("FrontDesk@example.com", "not-an-email")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details[0].field").value("email"));

        mvc.perform(post("/api/v1/accounts/registrations").contentType(MediaType.APPLICATION_JSON)
                        .content(REGISTER_BODY.replace("FrontDesk@example.com", "front!desk@example.com")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details[0].field").value("email"));
    }

    @Test
    void loginTokenOpensOnlyTheHotelsOwnPages() throws Exception {
        String owner = activeAccountToken("owner@example.com", "+16502530001");
        String other = activeAccountToken("other@example.com", "+16502530002");
        UUID city = main.queryForObject("SELECT id FROM city LIMIT 1", UUID.class);
        mvc.perform(post("/api/v1/properties/branches").header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Login test\",\"address\":\"1 Main St\",\"cityId\":\"" + city + "\"}"))
                .andExpect(status().isNoContent());

        try {
            mvc.perform(get("/api/v1/properties/branches").header("Authorization", "Bearer " + owner))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
            mvc.perform(get("/api/v1/properties/branches").header("Authorization", "Bearer " + other))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        } finally {
            main.update("DELETE FROM branch WHERE name = 'Login test'");
        }
    }

    @Test
    void hotelPagesRefuseRequestsWithoutAValidLoginToken() throws Exception {
        mvc.perform(get("/api/v1/bookings")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/bookings").header("Authorization", "Bearer made-up"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void inactiveAccountIsOnlyRevealedAfterTheRightPassword() throws Exception {
        register();
        mvc.perform(login("frontdesk@example.com", "Wrong12!"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_FAILED"));
        mvc.perform(login("frontdesk@example.com", "Harbor12!"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ACTIVATION_REQUIRED"));
    }

    private String activeAccountToken(String email, String phone) throws Exception {
        mvc.perform(post("/api/v1/accounts/registrations").contentType(MediaType.APPLICATION_JSON)
                        .content(REGISTER_BODY.replace("FrontDesk@example.com", email).replace("+16502530000", phone)))
                .andExpect(status().isAccepted());
        main.update("""
                UPDATE provider_account
                SET status = 'ACTIVE', activation_token_hash = NULL, activation_expires_at = NULL
                WHERE email = ?""", email);
        String reply = mvc.perform(login(email, "Harbor12!")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(reply, "$.accessToken");
    }

    private static MockHttpServletRequestBuilder login(String identifier, String password) {
        return post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"identifier\":\"" + identifier + "\",\"password\":\"" + password + "\"}");
    }

    private String register() throws Exception {
        mvc.perform(post("/api/v1/accounts/registrations").contentType(MediaType.APPLICATION_JSON)
                        .content(REGISTER_BODY))
                .andExpect(status().isAccepted());
        return tokenFrom(sentMail());
    }

    private SimpleMailMessage sentMail() {
        var message = org.mockito.ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, times(1)).send(message.capture());
        return message.getValue();
    }

    private String tokenFrom(SimpleMailMessage message) {
        Matcher matcher = ACTIVATION_URL.matcher(message.getText());
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }
}
