package com.resolum.intiva.platform.iam.interfaces.rest.controllers;

import com.resolum.intiva.platform.iam.application.internal.commandhandlers.UserCommandServiceImpl;
import com.resolum.intiva.platform.iam.application.internal.outboundservices.hashing.HashingService;
import com.resolum.intiva.platform.iam.application.internal.outboundservices.token.TokenService;
import com.resolum.intiva.platform.iam.domain.model.aggregates.User;
import com.resolum.intiva.platform.iam.domain.model.valueobjects.Email;
import com.resolum.intiva.platform.iam.domain.model.valueobjects.PasswordHash;
import com.resolum.intiva.platform.iam.infrastructure.persistence.jpa.repositories.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.Optional;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class SignInFailureRegressionTest {
    private final UserRepository users = mock(UserRepository.class);
    private final HashingService hashing = mock(HashingService.class);
    private final TokenService tokens = mock(TokenService.class);
    private MockMvc mvc;

    @BeforeEach void setUp() {
        var service = new UserCommandServiceImpl(users, hashing, tokens, null, null);
        mvc = MockMvcBuilders.standaloneSetup(new AuthenticationController(service)).build();
    }

    @Test void unknownEmailReturnsUnauthorizedWithoutIssuingToken() throws Exception {
        when(users.findUserByEmail_Email("missing@example.com")).thenReturn(Optional.empty());
        requestInvalidCredentials();
        verifyNoInteractions(tokens);
    }

    @Test void wrongPasswordHasTheSameResponseAsUnknownEmail() throws Exception {
        var user = new User(new Email("missing@example.com"), new PasswordHash("stored-hash"));
        when(users.findUserByEmail_Email("missing@example.com")).thenReturn(Optional.of(user));
        when(hashing.matches("WrongPassword1!", "stored-hash")).thenReturn(false);
        requestInvalidCredentials();
        verifyNoInteractions(tokens);
    }

    @Test void validCredentialsStillReturnAnAuthenticatedUser() throws Exception {
        var user = new User(new Email("missing@example.com"), new PasswordHash("stored-hash"));
        ReflectionTestUtils.setField(user, "id", 42L);
        when(users.findUserByEmail_Email("missing@example.com")).thenReturn(Optional.of(user));
        when(hashing.matches("WrongPassword1!", "stored-hash")).thenReturn(true);
        when(tokens.generateToken("missing@example.com")).thenReturn("local-test-token");
        mvc.perform(post("/api/v1/authentication/sign-in").contentType("application/json")
                .content("{\"email\":\"missing@example.com\",\"password\":\"WrongPassword1!\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.userId").value(42));
    }

    @Test void infrastructureFailureRemainsAnInternalErrorWithoutLeakingDetails() throws Exception {
        when(users.findUserByEmail_Email("missing@example.com")).thenThrow(new RuntimeException("private database details"));
        mvc.perform(post("/api/v1/authentication/sign-in").contentType("application/json")
                .content("{\"email\":\"missing@example.com\",\"password\":\"WrongPassword1!\"}"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value("Unable to sign in"));
    }

    private void requestInvalidCredentials() throws Exception {
        mvc.perform(post("/api/v1/authentication/sign-in").contentType("application/json")
                .content("{\"email\":\"missing@example.com\",\"password\":\"WrongPassword1!\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid credentials"));
    }
}
