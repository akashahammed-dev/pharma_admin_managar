package com.vaknis.pharmaadminmanagar;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.InputType;
import android.util.Log;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.android.volley.AuthFailureError;
import com.android.volley.DefaultRetryPolicy;
import com.android.volley.Request;
import com.android.volley.RequestQueue;
import com.android.volley.toolbox.StringRequest;
import com.android.volley.toolbox.Volley;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.HashMap;
import java.util.Map;

public class Login_Activity extends AppCompatActivity {

    private static final String TAG = "LOGIN_ACTIVITY";

    private EditText etUsername, etPassword;
    private ImageButton btnTogglePassword;
    private Button btnSignIn;
    private ProgressBar progressBarLogin;
    private TextView tvSupport;

    private boolean isPasswordVisible = false;

    public static final String PREF_NAME = "PharmaAdminPrefs";
    public static final String KEY_IS_LOGGED_IN = "isLoggedIn";
    public static final String KEY_USER_ID = "user_id";
    public static final String KEY_USERNAME = "username";
    public static final String KEY_ROLE = "role";

    private static final String LOGIN_URL = "http://192.168.0.193:8888/api/pharma/login.php";
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        SharedPreferences sharedPreferences = getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        boolean isLoggedIn = sharedPreferences.getBoolean(KEY_IS_LOGGED_IN, false);
        String savedRole = sharedPreferences.getString(KEY_ROLE, "");

        if (isLoggedIn && !savedRole.trim().isEmpty()) {
            openMainActivity();
            return;
        }

        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_login);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        etUsername = findViewById(R.id.etUsername);
        etPassword = findViewById(R.id.etPassword);
        btnTogglePassword = findViewById(R.id.btnTogglePassword);
        btnSignIn = findViewById(R.id.btnSignIn);
        progressBarLogin = findViewById(R.id.progressBarLogin);
        tvSupport = findViewById(R.id.tvSupport);

        progressBarLogin.setVisibility(View.GONE);

        btnTogglePassword.setOnClickListener(v -> togglePasswordVisibility());

        etPassword.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                attemptLogin();
                return true;
            }
            return false;
        });

        btnSignIn.setOnClickListener(v -> attemptLogin());

        tvSupport.setOnClickListener(v -> Toast.makeText(
                Login_Activity.this,
                "নতুন অ্যাকাউন্ট বা পাসওয়ার্ডের জন্য অ্যাডমিনের সাথে যোগাযোগ করুন",
                Toast.LENGTH_SHORT
        ).show());
    }

    private void togglePasswordVisibility() {
        int cursorPosition = etPassword.getSelectionEnd();
        if (isPasswordVisible) {
            etPassword.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
            btnTogglePassword.setImageResource(android.R.drawable.ic_menu_view);
            isPasswordVisible = false;
        } else {
            etPassword.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
            btnTogglePassword.setImageResource(android.R.drawable.ic_menu_close_clear_cancel);
            isPasswordVisible = true;
        }
        etPassword.setSelection(Math.max(cursorPosition, 0));
    }

    private void setLoadingState(boolean loading) {
        progressBarLogin.setVisibility(loading ? View.VISIBLE : View.GONE);
        btnSignIn.setEnabled(!loading);
        etUsername.setEnabled(!loading);
        etPassword.setEnabled(!loading);
        btnTogglePassword.setEnabled(!loading);
    }

    private void attemptLogin() {
        String username = etUsername.getText().toString().trim();
        String password = etPassword.getText().toString();

        if (username.isEmpty()) {
            etUsername.setError("ইউজারনেম দিন");
            etUsername.requestFocus();
            return;
        }

        if (password.trim().isEmpty()) {
            etPassword.setError("পাসওয়ার্ড দিন");
            etPassword.requestFocus();
            return;
        }

        setLoadingState(true);

        StringRequest stringRequest = new StringRequest(
                Request.Method.POST,
                LOGIN_URL,
                response -> {
                    setLoadingState(false);
                    try {
                        JSONObject jsonObject = new JSONObject(response);
                        boolean error = jsonObject.optBoolean("error", true);

                        if (!error) {
                            String role = jsonObject.optString("role", "").trim().toLowerCase();
                            String returnedUsername = jsonObject.optString("username", username);
                            int userId = jsonObject.optInt("user_id", 0);

                            if (role.equals("admin") || role.equals("manager") || role.equals("officer")) {
                                SharedPreferences prefs = getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
                                SharedPreferences.Editor editor = prefs.edit();
                                editor.putBoolean(KEY_IS_LOGGED_IN, true);
                                editor.putInt(KEY_USER_ID, userId);
                                editor.putString(KEY_USERNAME, returnedUsername);
                                editor.putString(KEY_ROLE, role);
                                editor.apply();

                                Toast.makeText(Login_Activity.this, "লগইন সফল", Toast.LENGTH_SHORT).show();
                                openMainActivity();
                            } else {
                                Toast.makeText(Login_Activity.this, "অজানা রোল: " + role, Toast.LENGTH_LONG).show();
                            }
                        } else {
                            String message = jsonObject.optString("message", "ইউজারনেম বা পাসওয়ার্ড সঠিক নয়");
                            Toast.makeText(Login_Activity.this, message, Toast.LENGTH_LONG).show();
                        }
                    } catch (JSONException e) {
                        Log.e(TAG, "JSON Parse Error: " + response, e);
                        Toast.makeText(Login_Activity.this, "সার্ভার রেসপন্স বুঝতে সমস্যা হচ্ছে", Toast.LENGTH_SHORT).show();
                    }
                },
                error -> {
                    setLoadingState(false);
                    String errMsg = (error.getMessage() != null && !error.getMessage().isEmpty())
                            ? error.getMessage()
                            : error.toString();
                    Log.e(TAG, "Volley Error: " + errMsg, error);
                    Toast.makeText(Login_Activity.this, "নেটওয়ার্ক এরর: " + errMsg, Toast.LENGTH_LONG).show();
                }
        ) {
            @Nullable
            @Override
            protected Map<String, String> getParams() throws AuthFailureError {
                Map<String, String> params = new HashMap<>();
                params.put("username", username);
                params.put("password", password);
                return params;
            }
        };

        stringRequest.setRetryPolicy(new DefaultRetryPolicy(
                15000,
                0,
                DefaultRetryPolicy.DEFAULT_BACKOFF_MULT
        ));

        RequestQueue requestQueue = Volley.newRequestQueue(this);
        requestQueue.add(stringRequest);
    }

    private void openMainActivity() {
        Intent intent = new Intent(Login_Activity.this, MainActivity.class);
        startActivity(intent);
        finish();
    }
}