package com.vaknis.pharmaadminmanagar;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.android.volley.DefaultRetryPolicy;
import com.android.volley.Request;
import com.android.volley.toolbox.StringRequest;
import com.android.volley.toolbox.Volley;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Locale;

public class UserDetailsActivity extends AppCompatActivity {

    public static final String EXTRA_USER_ID = "extra_user_id";
    public static final String EXTRA_USER_NAME = "extra_user_name";
    public static final String EXTRA_USER_USERNAME = "extra_user_username";
    public static final String EXTRA_USER_PHONE = "extra_user_phone";
    public static final String EXTRA_USER_ROLE = "extra_user_role";
    public static final String EXTRA_USER_CUSTOMERS = "extra_user_customers";
    public static final String EXTRA_USER_ORDERS = "extra_user_orders";
    public static final String EXTRA_USER_DUE = "extra_user_due";

    private static final String TAG = "USER_DETAILS";
    private static final String GET_USER_DETAILS_URL = "http://192.168.0.193:8888/api/pharma/get_user_details.php";

    private static final String[] PERIOD_LABELS = {
            "Today",
            "Last 3 Days",
            "Last 7 Days",
            "Last 10 Days",
            "Last 15 Days",
            "Last 30 Days (1 Month)",
            "Last 1 Year",
            "All Time"
    };

    private static final String[] PERIOD_KEYS = {
            "today",
            "3days",
            "7days",
            "10days",
            "15days",
            "30days",
            "1year",
            "all"
    };

    private TextView tvName, tvRole, tvId, tvUsername, tvPhone, tvPharmacies, tvOrders, tvPaid, tvDue;
    private TextView tvPeriodLabel, tvPeriodOrders, tvPeriodSales, tvPeriodPaid, tvPeriodDue;
    private Spinner spDatePeriod;

    private int targetUserId = -1;
    private String currentRole = "";
    private String selectedPeriodKey = "today";
    private String selectedPeriodLabel = "Today";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_user_details);

        SharedPreferences prefs = getSharedPreferences(Login_Activity.PREF_NAME, Context.MODE_PRIVATE);
        currentRole = prefs.getString(Login_Activity.KEY_ROLE, "").trim().toLowerCase(Locale.ROOT);

        targetUserId = getIntent().getIntExtra(EXTRA_USER_ID, -1);
        if (targetUserId <= 0) {
            Toast.makeText(this, "Invalid user", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        tvName = findViewById(R.id.tvDetailUserName);
        tvRole = findViewById(R.id.tvDetailUserRole);
        tvId = findViewById(R.id.tvDetailUserId);
        tvUsername = findViewById(R.id.tvDetailUserUsername);
        tvPhone = findViewById(R.id.tvDetailUserPhone);
        tvPharmacies = findViewById(R.id.tvDetailUserPharmacies);
        tvOrders = findViewById(R.id.tvDetailUserOrders);
        tvPaid = findViewById(R.id.tvDetailUserPaid);
        tvDue = findViewById(R.id.tvDetailUserDue);

        spDatePeriod = findViewById(R.id.spDatePeriod);
        tvPeriodLabel = findViewById(R.id.tvPeriodLabel);
        tvPeriodOrders = findViewById(R.id.tvPeriodOrders);
        tvPeriodSales = findViewById(R.id.tvPeriodSales);
        tvPeriodPaid = findViewById(R.id.tvPeriodPaid);
        tvPeriodDue = findViewById(R.id.tvPeriodDue);

        // Intent থেকে প্রাথমিক তথ্য বসিয়ে দেওয়া
        String name = getIntent().getStringExtra(EXTRA_USER_NAME);
        String username = getIntent().getStringExtra(EXTRA_USER_USERNAME);
        String phone = getIntent().getStringExtra(EXTRA_USER_PHONE);
        String role = getIntent().getStringExtra(EXTRA_USER_ROLE);
        int customers = getIntent().getIntExtra(EXTRA_USER_CUSTOMERS, 0);
        int orders = getIntent().getIntExtra(EXTRA_USER_ORDERS, 0);
        String due = getIntent().getStringExtra(EXTRA_USER_DUE);

        bindBasicUser(targetUserId, name, username, phone, role, customers, orders, "0.00", due);

        ArrayAdapter<String> periodAdapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_spinner_item,
                PERIOD_LABELS
        );
        periodAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spDatePeriod.setAdapter(periodAdapter);

        spDatePeriod.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (position >= 0 && position < PERIOD_KEYS.length) {
                    selectedPeriodKey = PERIOD_KEYS[position];
                    selectedPeriodLabel = PERIOD_LABELS[position];
                    fetchUserDetailsWithPeriod();
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        fetchUserDetailsWithPeriod();
    }

    private void bindBasicUser(int id, String name, String username, String phone, String role,
                               int customers, int orders, String paid, String due) {
        String displayName = (name == null || name.trim().isEmpty()) ? "User #" + id : name.trim();
        String displayRole = (role == null || role.trim().isEmpty()) ? "OFFICER" : role.trim().toUpperCase(Locale.ROOT);
        String displayUsername = (username == null || username.trim().isEmpty()) ? "N/A" : username.trim();
        String displayPhone = (phone == null || phone.trim().isEmpty()) ? "N/A" : phone.trim();
        String displayPaid = (paid == null || paid.trim().isEmpty()) ? "0.00" : paid.trim();
        String displayDue = (due == null || due.trim().isEmpty()) ? "0.00" : due.trim();

        tvName.setText(displayName);
        tvRole.setText(displayRole);
        tvId.setText("User ID: " + id);
        tvUsername.setText("Username: " + displayUsername);
        tvPhone.setText("Phone: " + displayPhone);
        tvPharmacies.setText("Total Pharmacies: " + customers);
        tvOrders.setText("Total Orders: " + orders);
        tvPaid.setText("Total Paid: ৳ " + displayPaid);
        tvDue.setText("Total Due: ৳ " + displayDue);
    }

    private void fetchUserDetailsWithPeriod() {
        String url = Uri.parse(GET_USER_DETAILS_URL).buildUpon()
                .appendQueryParameter("role", currentRole)
                .appendQueryParameter("user_id", String.valueOf(targetUserId))
                .appendQueryParameter("period", selectedPeriodKey)
                .build()
                .toString();

        StringRequest req = new StringRequest(
                Request.Method.GET,
                url,
                response -> {
                    String clean = response == null ? "" : response.trim();
                    int idx = clean.indexOf("{");
                    if (idx > 0) clean = clean.substring(idx);

                    try {
                        JSONObject obj = new JSONObject(clean);
                        if (obj.optBoolean("error", true)) {
                            Toast.makeText(this, obj.optString("message", "Failed to load user details"), Toast.LENGTH_SHORT).show();
                            return;
                        }

                        JSONObject userObj = obj.optJSONObject("user");
                        if (userObj != null) {
                            bindBasicUser(
                                    userObj.optInt("id", targetUserId),
                                    userObj.optString("name", ""),
                                    userObj.optString("username", ""),
                                    userObj.optString("phone", ""),
                                    userObj.optString("role", "officer"),
                                    userObj.optInt("total_customers", 0),
                                    userObj.optInt("total_orders", 0),
                                    userObj.optString("total_paid", "0.00"),
                                    userObj.optString("total_due", "0.00")
                            );
                        }

                        JSONObject periodObj = obj.optJSONObject("period_summary");
                        if (periodObj != null) {
                            int pOrders = periodObj.optInt("orders_count", 0);
                            String pSales = periodObj.optString("sales_amount", "0.00");
                            String pPaid = periodObj.optString("paid_amount", "0.00");
                            String pDue = periodObj.optString("due_amount", "0.00");

                            tvPeriodLabel.setText("Selected Range: " + selectedPeriodLabel);
                            tvPeriodOrders.setText("Orders in Period: " + pOrders);
                            tvPeriodSales.setText("Sales in Period: ৳ " + pSales);
                            tvPeriodPaid.setText("Paid in Period: ৳ " + pPaid);
                            tvPeriodDue.setText("Due in Period: ৳ " + pDue);
                        }

                    } catch (JSONException e) {
                        Log.e(TAG, "User details JSON error: " + response, e);
                        Toast.makeText(this, "Invalid server response", Toast.LENGTH_SHORT).show();
                    }
                },
                err -> Toast.makeText(this, "Network error loading user details", Toast.LENGTH_SHORT).show()
        );

        req.setRetryPolicy(new DefaultRetryPolicy(15000, 0, DefaultRetryPolicy.DEFAULT_BACKOFF_MULT));
        Volley.newRequestQueue(this).add(req);
    }
}