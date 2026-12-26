package com.partnerfinder.app.models;

/**
 * JSON returned by POST /api/auth/login:
 * {"success":true,"message":"Login successful","token":"uuid","username":"admin"}
 */
public class LoginResponse {

    private boolean success;
    private String message;
    private String token;
    private String username;

    public boolean isSuccess() {
        return success;
    }

    public String getMessage() {
        return message;
    }

    public String getToken() {
        return token;
    }

    public String getUsername() {
        return username;
    }
}
