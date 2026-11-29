package com.chirag.patientservice.controller;

import com.chirag.common.security.CommonSecurityAutoConfiguration;
import com.chirag.common.security.JwtIssuer;
import com.chirag.common.security.Role;
import com.chirag.patientservice.dto.request.ChangePasswordRequest;
import com.chirag.patientservice.dto.request.LoginRequest;
import com.chirag.patientservice.dto.request.RegisterRequest;
import com.chirag.patientservice.dto.response.LoginResponse;
import com.chirag.patientservice.dto.response.PatientResponse;
import com.chirag.patientservice.exception.ConflictException;
import com.chirag.patientservice.exception.InvalidCredentialsException;
import com.chirag.patientservice.service.AuthService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// The real security filter chain runs here, with real tokens. Only the service behind the controller is a mock.
// The public paths (register and login) come from application.yml, so this test also guards that setting.
@WebMvcTest(AuthController.class)
@Import(CommonSecurityAutoConfiguration.class)
@TestPropertySource(properties = "app.security.jwt.secret=" + TestTokens.SECRET)
class AuthControllerTest {

    private static final UUID PATIENT_ID = UUID.fromString("20000000-0000-4000-8000-000000000001");
    private static final UUID PHARMACY_ID = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final UUID USER_ID = UUID.fromString("30000000-0000-4000-8000-000000000001");

    private static final String REGISTER_BODY = """
            {
              "firstName": "Priya",
              "lastName": "Nair",
              "dateOfBirth": "1994-03-12",
              "email": "priya.nair@demo.test",
              "phone": "+91 98765 43210",
              "password": "Priya@12345"
            }
            """;

    private static final String LOGIN_BODY = """
            { "email": "rohan.mehta@demo.test", "password": "Demo@12345" }
            """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtIssuer jwtIssuer;

    @MockBean
    private AuthService authService;

    // ------------------------------------------------------------------ register and login need no token

    @Test
    void register_needsNoToken() throws Exception {
        when(authService.register(any(RegisterRequest.class))).thenReturn(new PatientResponse(
                PATIENT_ID, "Priya", "Nair", LocalDate.of(1994, 3, 12), "priya.nair@demo.test", "+91 98765 43210", null));

        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(REGISTER_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.patientId").value(PATIENT_ID.toString()))
                .andExpect(jsonPath("$.email").value("priya.nair@demo.test"));
    }

    @Test
    void register_withAShortPassword_answers400NamingTheField() throws Exception {
        String body = REGISTER_BODY.replace("Priya@12345", "short");

        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("password: must be 8 to 72 characters")));
        verify(authService, never()).register(any(RegisterRequest.class));
    }

    @Test
    void register_withAnEmailThatIsTaken_answers409() throws Exception {
        when(authService.register(any(RegisterRequest.class)))
                .thenThrow(new ConflictException("An account with this email already exists"));

        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(REGISTER_BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", containsString("already exists")));
    }

    @Test
    void login_needsNoToken_andReturnsTheTokenAndWhoItIsFor() throws Exception {
        when(authService.login(any(LoginRequest.class))).thenReturn(new LoginResponse(
                "the.token.value", "Bearer", 3600, USER_ID, Role.PATIENT, PATIENT_ID, null));

        mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(LOGIN_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("the.token.value"))
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresInSeconds").value(3600))
                .andExpect(jsonPath("$.role").value("PATIENT"))
                .andExpect(jsonPath("$.patientId").value(PATIENT_ID.toString()));
    }

    @Test
    void login_withAWrongPassword_answers401InTheStandardShape() throws Exception {
        when(authService.login(any(LoginRequest.class))).thenThrow(new InvalidCredentialsException());

        mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(LOGIN_BODY))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value("Invalid email or password"))
                .andExpect(jsonPath("$.path").value("/api/v1/auth/login"));
    }

    // ------------------------------------------------------------------ every other call needs a good token

    @Test
    void me_withoutAToken_answers401InTheStandardShape() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Bearer"))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"))
                .andExpect(jsonPath("$.message", containsString("Log in again")))
                .andExpect(jsonPath("$.path").value("/api/v1/auth/me"));
    }

    @Test
    void me_withAGarbageToken_answers401() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer this-is-not-a-token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void me_withATokenFromAnotherSecret_answers401() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", TestTokens.bearerFromAnotherSecret()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void me_withAnExpiredToken_answers401() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", TestTokens.bearerThatHasExpired()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void me_forAPatient_showsTheRoleAndThePatientIdFromTheToken() throws Exception {
        String token = TestTokens.bearer(jwtIssuer, Role.PATIENT, PATIENT_ID, null);

        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("PATIENT"))
                .andExpect(jsonPath("$.patientId").value(PATIENT_ID.toString()))
                .andExpect(jsonPath("$.pharmacyId").doesNotExist());
    }

    @Test
    void me_forAPharmacy_showsTheRoleAndThePharmacyIdFromTheToken() throws Exception {
        String token = TestTokens.bearer(jwtIssuer, Role.PHARMACY, null, PHARMACY_ID);

        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("PHARMACY"))
                .andExpect(jsonPath("$.pharmacyId").value(PHARMACY_ID.toString()));
    }

    // ------------------------------------------------------------------ change password

    @Test
    void changePassword_needsALogin() throws Exception {
        mockMvc.perform(post("/api/v1/auth/change-password").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"Demo@12345\",\"newPassword\":\"Newer@67890\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void changePassword_aLoggedInPatientGets204_andTheServiceGetsTheUserIdFromTheToken() throws Exception {
        String token = TestTokens.bearer(jwtIssuer, Role.PATIENT, PATIENT_ID, null);

        mockMvc.perform(post("/api/v1/auth/change-password").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"Demo@12345\",\"newPassword\":\"Newer@67890\"}"))
                .andExpect(status().isNoContent());
        verify(authService).changePassword(any(UUID.class), any(ChangePasswordRequest.class));
    }

    @Test
    void changePassword_aShortNewPasswordIs400() throws Exception {
        String token = TestTokens.bearer(jwtIssuer, Role.PATIENT, PATIENT_ID, null);

        mockMvc.perform(post("/api/v1/auth/change-password").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"Demo@12345\",\"newPassword\":\"short\"}"))
                .andExpect(status().isBadRequest());
    }
}
