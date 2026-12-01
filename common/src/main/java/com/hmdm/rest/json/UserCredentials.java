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

package com.hmdm.rest.json;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.swagger.v3.oas.annotations.media.Schema;

import java.io.Serializable;

@Schema(description = "The credentials to be used for authenticating the user to application")
@JsonIgnoreProperties(ignoreUnknown = true)
public class UserCredentials implements Serializable {

    private static final long serialVersionUID = 7107010132749776504L;
    
    @Schema(description = "A username to be used for authentication")
    private String login;

    @Schema(description = "A password to be used for authentication (MD5-hash)")
    private String password;

    @Schema(hidden = true)
    @Deprecated
    private String email;

    public UserCredentials() {
    }

    public String getLogin() {
        return this.login;
    }

    public void setLogin(String login) {
        this.login = login;
    }

    public String getPassword() {
        return this.password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    // Used by the JWT login only: the web panel login verifies the code in a separate step
    @Schema(description = "A two-factor authentication code (TOTP). Required by the JWT login if two-factor " +
            "authentication is enabled")
    private String code;

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    @Deprecated
    public String getEmail() {
        return this.email;
    }

    @Deprecated
    public void setEmail(String email) {
        this.email = email;
    }
}
