/*
 *
 * Headwind MDM: Open Source Android MDM Software
 * https://h-mdm.com
 *
 * Copyright (C) 2019 Headwind Solutions LLC (http://h-sms.com)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *       http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 */

package com.hmdm.security.jwt.rest;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import com.hmdm.persistence.CustomerDAO;
import com.hmdm.persistence.domain.Settings;
import dev.samstevens.totp.code.CodeVerifier;
import dev.samstevens.totp.code.DefaultCodeGenerator;
import dev.samstevens.totp.code.DefaultCodeVerifier;
import dev.samstevens.totp.time.SystemTimeProvider;
import com.hmdm.util.BackgroundTaskRunnerService;
import com.hmdm.util.PasswordUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.hmdm.persistence.UnsecureDAO;
import com.hmdm.persistence.domain.User;
import com.hmdm.rest.json.UserCredentials;
import com.hmdm.security.jwt.TokenProvider;

import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

/**
 * <p>A resource for authenticating the requests bearing the JWT-token.</p>
 *
 * @author isv
 */
@Singleton
@Path( "/public/jwt" )
@Tag(name = "Authentication")
public class JWTAuthResource {

    /**
     * <p>A name of HTTP request's "Authorization" header.</p>
     */
    private static final String AUTHORIZATION_HEADER = "Authorization";

    /**
     * <p>A logger used for logging various events encountered during the lifecycle.</p>
     */
    private final Logger log = LoggerFactory.getLogger("JWTAuth");

    /**
     * <p>A verifier of 2FA codes, configured like the one in the twofactor plugin (SHA1, 6 digits, 30 s).</p>
     */
    private static final CodeVerifier CODE_VERIFIER =
            new DefaultCodeVerifier(new DefaultCodeGenerator(), new SystemTimeProvider());

    private TokenProvider tokenProvider;

    private UnsecureDAO userDAO;

    private CustomerDAO customerDAO;

    private BackgroundTaskRunnerService taskRunner;

    /**
     * <p>A constructor required by Swagger.</p>
     */
    public JWTAuthResource() {
    }

    /**
     * <p>Constructs new <code>JWTAuthResource</code> instance. This implementation does nothing.</p>
     */
    @Inject
    public JWTAuthResource(TokenProvider tokenProvider,
                           UnsecureDAO userDAO,
                           CustomerDAO customerDAO,
                           BackgroundTaskRunnerService taskRunner) {
        this.tokenProvider = tokenProvider;
        this.userDAO = userDAO;
        this.customerDAO = customerDAO;
        this.taskRunner = taskRunner;
    }

    // =================================================================================================================
    @Operation(
            summary = "Authenticate client",
            description  = "Authenticates the client using provided credentials and responds with JWT token in case of " +
                    "success. The password field should contain the MD5 hash of the actual password. " +
                    "The returned JWT token must be included into 'Authorization' header for all " +
                    "sub-sequent requests from the same client. " +
                    "If two-factor authentication is enabled, the code field must contain the current 2FA code."
    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "Authenticated",
                    headers = {
                            @Header(
                                    name = AUTHORIZATION_HEADER,                 // formerly @ResponseHeader
                                    description = "Bearer JWT token",
                                    schema = @Schema(type = "string", example = "Bearer eyJhbGciOiJIUzI1...")
                            )
                    },
                    content = @Content(                                  // formerly response = JWTToken.class
                            mediaType = "application/json",
                            schema = @Schema(implementation = JWTToken.class)
                    )
            ),
            @ApiResponse(responseCode = "400", description = "Bad request"),
            @ApiResponse(responseCode = "401", description = "Unauthorized")
    })
    @POST
    @Path( "/login" )
    @Consumes( MediaType.APPLICATION_JSON )
    @Produces( MediaType.APPLICATION_JSON )
    public Response login(UserCredentials credentials){
        try {
            if (credentials.getLogin() == null || credentials.getPassword() == null) {
                return Response.status(Response.Status.BAD_REQUEST).build();
            }

            User user = userDAO.findByLoginOrEmail(credentials.getLogin());
            if (user == null) {
                Thread.sleep(1000);
                return Response.status(Response.Status.UNAUTHORIZED).build();
            } else if (user.getLastLoginFail() > System.currentTimeMillis() - 1000) {
                Thread.sleep(1000);
                return Response.status(Response.Status.UNAUTHORIZED).build();
            } else if (!PasswordUtil.passwordMatch(credentials.getPassword(), user.getPassword())) {
                userDAO.setUserLoginFailTime(user, System.currentTimeMillis());
                Thread.sleep(1000);
                return Response.status(Response.Status.UNAUTHORIZED).build();
            } else if (!isTwoFactorPassed(userDAO.getSettings(user.getCustomerId()), user, credentials.getCode(),
                    CODE_VERIFIER)) {
                // The JWT grants full API access, so the second factor is checked before the token is issued.
                // A wrong code counts as a failed login to slow down guessing
                log.warn("JWT login of user {} rejected: two-factor code missing or invalid", user.getLogin());
                userDAO.setUserLoginFailTime(user, System.currentTimeMillis());
                Thread.sleep(1000);
                return Response.status(Response.Status.UNAUTHORIZED).build();
            } else {
                this.taskRunner.submitTask(() -> {
                    this.customerDAO.recordLastLoginTime(user.getCustomerId(), System.currentTimeMillis());
                });

                if (user.getAuthToken() == null || user.getAuthToken().length() == 0) {
                    user.setAuthToken(PasswordUtil.generateToken());
                    user.setNewPassword(user.getPassword());        // copy value for setUserNewPasswordUnsecure
                    userDAO.setUserNewPasswordUnsecure(user);
                }
                user.setPassword(null);

                String token = tokenProvider.createToken(user, false);

                JWTToken result = new JWTToken(token);

                Response.ResponseBuilder response = Response.ok(result);
                response.header(AUTHORIZATION_HEADER, "Bearer " + token);

                return response.build();
            }
        } catch (Exception e) {
            log.error("Unexpected error when authenticating user", e);
            return Response.serverError().build();
        }
    }

    /**
     * <p>Checks the second authentication factor. If two-factor authentication is enabled for the user's customer,
     * the user must have the 2FA secret (set up in the web panel) and supply a valid code.</p>
     *
     * @param settings the settings of the user's customer (may be <code>null</code>).
     * @param user the user being authenticated.
     * @param code the code supplied by the client (may be <code>null</code>).
     * @param verifier a TOTP code verifier.
     * @return <code>true</code> if 2FA is disabled or the code is valid; <code>false</code> otherwise.
     */
    static boolean isTwoFactorPassed(Settings settings, User user, String code, CodeVerifier verifier) {
        if (settings == null || !settings.isTwoFactor()) {
            return true;
        }
        // 2FA isn't set up yet: it can only be set up in the web panel, which shows the QR code
        if (user.getTwoFactorSecret() == null || code == null) {
            return false;
        }
        return verifier.isValidCode(user.getTwoFactorSecret(), code.trim());
    }
}
