package com.partnerfinder.app.activities;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.View;
import android.view.inputmethod.EditorInfo;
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

/**
 * Sign-in screen. Failures are shown in an inline error banner (plus a toast)
 * so the message stays on screen while the user corrects the fields, and
 * pressing "Done" on the keyboard submits the form.
 */
public class LoginActivity extends AppCompatActivity {

    private TextInputLayout tilUsername, tilPassword;
    private TextInputEditText etUsername, etPassword;
    private MaterialButton btnLogin;
    private ProgressBar pbLogin;
    private TextView tvActiveUsers;
    private View cardLoginError;
    private TextView tvLoginError;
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
        apiService = ApiClient.getApiService(this);

        tilUsername   = findViewById(R.id.tilUsername);
        tilPassword   = findViewById(R.id.tilPassword);
        etUsername    = findViewById(R.id.etUsername);
        etPassword    = findViewById(R.id.etPassword);
        btnLogin      = findViewById(R.id.btnLogin);
        pbLogin       = findViewById(R.id.pbLogin);
        tvActiveUsers = findViewById(R.id.tvActiveUsers);
        cardLoginError = findViewById(R.id.cardLoginError);
        tvLoginError  = findViewById(R.id.tvLoginError);

        btnLogin.setOnClickListener(v -> attemptLogin());

        etPassword.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                attemptLogin();
                return true;
            }
            return false;
        });

        // Editing either field hides a previous error, keeping the form calm.
        etUsername.setOnFocusChangeListener((v, hasFocus) -> { if (hasFocus) hideError(); });
        etPassword.setOnFocusChangeListener((v, hasFocus) -> { if (hasFocus) hideError(); });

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
        hideError();

        if (username.isEmpty()) {
            tilUsername.setError(getString(R.string.error_username_required));
            tilUsername.requestFocus();
            return;
        }
        if (password.isEmpty()) {
            tilPassword.setError(getString(R.string.error_password_required));
            tilPassword.requestFocus();
            return;
        }

        setLoading(true);
        apiService.login(new LoginRequest(username, password)).enqueue(new Callback<LoginResponse>() {
            @Override
            public void onResponse(Call<LoginResponse> call, Response<LoginResponse> response) {
                setLoading(false);
                LoginResponse body = response.body();
                if (response.isSuccessful() && body != null && body.isSuccess()
                        && body.getToken() != null) {
                    sessionManager.saveLogin(body.getToken(), body.getUsername());
                    openSearchScreen();
                    return;
                }
                if (response.code() == 401 || response.code() == 403
                        || (body != null && !body.isSuccess())) {
                    showError(getString(R.string.invalid_credentials));
                } else {
                    showError(getString(R.string.login_failed, response.code()));
                }
            }

            @Override
            public void onFailure(Call<LoginResponse> call, Throwable t) {
                setLoading(false);
                showError(getString(R.string.login_network));
            }
        });
    }

    private void showError(String message) {
        tvLoginError.setText(message);
        cardLoginError.setVisibility(View.VISIBLE);
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private void hideError() {
        if (cardLoginError != null) cardLoginError.setVisibility(View.GONE);
    }

    private void setLoading(boolean loading) {
        pbLogin.setVisibility(loading ? View.VISIBLE : View.GONE);
        btnLogin.setEnabled(!loading);
        btnLogin.setText(loading ? R.string.signing_in : R.string.btn_login);
        etUsername.setEnabled(!loading);
        etPassword.setEnabled(!loading);
    }

    private void openSearchScreen() {
        startActivity(new Intent(this, SearchActivity.class));
        finish();
    }
}
