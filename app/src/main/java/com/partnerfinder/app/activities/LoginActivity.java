package com.partnerfinder.app.activities;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.partnerfinder.app.R;
import com.partnerfinder.app.api.ApiClient;
import com.partnerfinder.app.api.ApiService;
import com.partnerfinder.app.models.LoginRequest;
import com.partnerfinder.app.models.LoginResponse;
import com.partnerfinder.app.utils.ActiveUsersHelper;
import com.partnerfinder.app.utils.SessionManager;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class LoginActivity extends AppCompatActivity {

    private TextInputLayout tilUsername, tilPassword;
    private TextInputEditText etUsername, etPassword;
    private MaterialButton btnLogin;
    private ProgressBar pbLogin;
    private TextView tvActiveUsers;
    private SessionManager sessionManager;
    private ApiService apiService;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        sessionManager = new SessionManager(this);

        if (sessionManager.isLoggedIn()) {
            openSearchScreen();
            return;
        }

        setContentView(R.layout.activity_login);
        apiService = ApiClient.getApiService();

        tilUsername   = findViewById(R.id.tilUsername);
        tilPassword   = findViewById(R.id.tilPassword);
        etUsername    = findViewById(R.id.etUsername);
        etPassword    = findViewById(R.id.etPassword);
        btnLogin      = findViewById(R.id.btnLogin);
        pbLogin       = findViewById(R.id.pbLogin);
        tvActiveUsers = findViewById(R.id.tvActiveUsers);

        btnLogin.setOnClickListener(v -> attemptLogin());

        if (tvActiveUsers != null) {
            fetchActiveUsers();
        }
    }

    private void fetchActiveUsers() {
        ActiveUsersHelper.fetch(apiService, count -> {
            if (isFinishing() || isDestroyed()) return;
            String text = "● " + count + " " + getString(R.string.active_users_suffix);
            SpannableString span = new SpannableString(text);
            span.setSpan(new ForegroundColorSpan(Color.parseColor("#22C55E")),
                    0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            tvActiveUsers.setText(span);
            tvActiveUsers.setVisibility(View.VISIBLE);
        });
    }

    private void attemptLogin() {
        String username = etUsername.getText() != null ? etUsername.getText().toString().trim() : "";
        String password = etPassword.getText() != null ? etPassword.getText().toString() : "";

        tilUsername.setError(null);
        tilPassword.setError(null);

        if (username.isEmpty()) {
            tilUsername.setError(getString(R.string.error_username_required));
            return;
        }
        if (password.isEmpty()) {
            tilPassword.setError(getString(R.string.error_password_required));
            return;
        }

        setLoading(true);
        apiService.login(new LoginRequest(username, password)).enqueue(new Callback<LoginResponse>() {
            @Override
            public void onResponse(Call<LoginResponse> call, Response<LoginResponse> response) {
                setLoading(false);
                LoginResponse body = response.body();
                if (response.isSuccessful() && body != null && body.isSuccess()) {
                    sessionManager.saveLogin(body.getToken(), body.getUsername());
                    openSearchScreen();
                } else {
                    Toast.makeText(LoginActivity.this,
                            R.string.invalid_credentials, Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onFailure(Call<LoginResponse> call, Throwable t) {
                setLoading(false);
                Toast.makeText(LoginActivity.this,
                        getString(R.string.network_error, t.getMessage()), Toast.LENGTH_LONG).show();
            }
        });
    }

    private void setLoading(boolean loading) {
        pbLogin.setVisibility(loading ? View.VISIBLE : View.GONE);
        btnLogin.setEnabled(!loading);
        btnLogin.setText(loading ? R.string.signing_in : R.string.btn_login);
    }

    private void openSearchScreen() {
        startActivity(new Intent(this, SearchActivity.class));
        finish();
    }
}