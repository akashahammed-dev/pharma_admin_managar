package com.vaknis.pharmaadminmanagar;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.android.volley.DefaultRetryPolicy;
import com.android.volley.Request;
import com.android.volley.toolbox.JsonObjectRequest;
import com.android.volley.toolbox.StringRequest;
import com.android.volley.toolbox.Volley;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import org.json.JSONArray;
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
    private static final String TOGGLE_OFFICER_STATUS_URL = "http://192.168.0.193:8888/api/pharma/toggle_officer_status.php";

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
    private TextView tvAccountStatusBadge;
    private MaterialButton btnToggleOfficerStatus;
    private MaterialButton btnLogout;
    private Spinner spDatePeriod;

    private MaterialCardView cardAdminHandover;
    private TextView tvHandoverPending, tvHandoverBreakdown, tvHandoverRecentList;

    private int currentUserId = -1;
    private int targetUserId = -1;
    private String currentRole = "";
    private String targetRole = "officer";
    private int targetIsActive = 1;
    private String selectedPeriodKey = "today";
    private String selectedPeriodLabel = "Today";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_user_details);

        SharedPreferences prefs = getSharedPreferences(Login_Activity.PREF_NAME, Context.MODE_PRIVATE);
        currentUserId = prefs.getInt(Login_Activity.KEY_USER_ID, -1);
        currentRole = prefs.getString(Login_Activity.KEY_ROLE, "").trim().toLowerCase(Locale.ROOT);

        targetUserId = getIntent().getIntExtra(EXTRA_USER_ID, -1);
        if (targetUserId <= 0) {
            Toast.makeText(this, "Invalid user", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        boolean isAdmin = "admin".equals(currentRole);
        boolean isOwnProfile = currentUserId > 0 && currentUserId == targetUserId;
        if (!isAdmin && !isOwnProfile) {
            Toast.makeText(this, "Access denied. You can only view your own profile.", Toast.LENGTH_SHORT).show();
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

        attachStatusToggleHandoverAndLogoutControls();

        String name = getIntent().getStringExtra(EXTRA_USER_NAME);
        String username = getIntent().getStringExtra(EXTRA_USER_USERNAME);
        String phone = getIntent().getStringExtra(EXTRA_USER_PHONE);
        String role = getIntent().getStringExtra(EXTRA_USER_ROLE);
        int customers = getIntent().getIntExtra(EXTRA_USER_CUSTOMERS, 0);
        int orders = getIntent().getIntExtra(EXTRA_USER_ORDERS, 0);
        String due = getIntent().getStringExtra(EXTRA_USER_DUE);

        targetRole = (role == null || role.trim().isEmpty()) ? "officer" : role.trim().toLowerCase(Locale.ROOT);
        bindBasicUser(targetUserId, name, username, phone, role, customers, orders, "0.00", due);
        updateStatusUi();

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

    private void attachStatusToggleHandoverAndLogoutControls() {
        if (tvRole == null || !(tvRole.getParent() instanceof ViewGroup)) return;
        ViewGroup parent = (ViewGroup) tvRole.getParent();
        float density = getResources().getDisplayMetrics().density;

        tvAccountStatusBadge = new TextView(this);
        LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        badgeLp.topMargin = (int) (8 * density);
        badgeLp.bottomMargin = (int) (6 * density);
        tvAccountStatusBadge.setLayoutParams(badgeLp);
        tvAccountStatusBadge.setText("Account Status: ACTIVE");
        tvAccountStatusBadge.setTextSize(12f);
        tvAccountStatusBadge.setPadding(
                (int) (10 * density),
                (int) (4 * density),
                (int) (10 * density),
                (int) (4 * density)
        );

        int roleIdx = parent.indexOfChild(tvRole);
        parent.addView(tvAccountStatusBadge, roleIdx >= 0 ? roleIdx + 1 : parent.getChildCount());

        btnToggleOfficerStatus = new MaterialButton(this);
        btnToggleOfficerStatus.setText("Deactivate Officer");
        btnToggleOfficerStatus.setVisibility(View.GONE);
        btnToggleOfficerStatus.setOnClickListener(v -> confirmToggleOfficerStatus());

        int anchorIdx = spDatePeriod != null ? parent.indexOfChild(spDatePeriod) : -1;
        parent.addView(btnToggleOfficerStatus, anchorIdx >= 0 ? anchorIdx : parent.getChildCount());

        if ("admin".equals(currentRole) && currentUserId != targetUserId) {
            cardAdminHandover = new MaterialCardView(this);
            LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            cardLp.topMargin = (int) (14 * density);
            cardAdminHandover.setLayoutParams(cardLp);
            cardAdminHandover.setCardElevation(3f * density);
            cardAdminHandover.setRadius(10f * density);
            cardAdminHandover.setCardBackgroundColor(Color.parseColor("#F8FAFC"));

            LinearLayout inner = new LinearLayout(this);
            inner.setOrientation(LinearLayout.VERTICAL);
            int pad = (int) (14 * density);
            inner.setPadding(pad, pad, pad, pad);

            TextView tvTitle = new TextView(this);
            tvTitle.setText("Cash Handover Summary (Admin Only)");
            tvTitle.setTextSize(15f);
            tvTitle.setTextColor(Color.parseColor("#1E293B"));
            inner.addView(tvTitle);

            tvHandoverPending = new TextView(this);
            tvHandoverPending.setText("Total Pending Handover: ৳ 0.00");
            tvHandoverPending.setTextSize(15f);
            tvHandoverPending.setTextColor(Color.parseColor("#C62828"));
            tvHandoverPending.setPadding(0, (int) (4 * density), 0, (int) (2 * density));
            inner.addView(tvHandoverPending);

            tvHandoverBreakdown = new TextView(this);
            tvHandoverBreakdown.setText("Collected: ৳ 0.00 | Received: ৳ 0.00");
            tvHandoverBreakdown.setTextSize(13f);
            tvHandoverBreakdown.setTextColor(Color.parseColor("#334155"));
            inner.addView(tvHandoverBreakdown);

            tvHandoverRecentList = new TextView(this);
            tvHandoverRecentList.setTextSize(12f);
            tvHandoverRecentList.setTextColor(Color.parseColor("#475569"));
            tvHandoverRecentList.setPadding(0, (int) (8 * density), 0, 0);
            tvHandoverRecentList.setVisibility(View.GONE);
            inner.addView(tvHandoverRecentList);

            cardAdminHandover.addView(inner);
            parent.addView(cardAdminHandover);
        }

        if (currentUserId > 0 && currentUserId == targetUserId) {
            btnLogout = new MaterialButton(this);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    (int) (46 * density)
            );
            lp.topMargin = (int) (16 * density);
            btnLogout.setLayoutParams(lp);
            btnLogout.setText("Logout");
            btnLogout.setAllCaps(false);
            btnLogout.setBackgroundColor(Color.parseColor("#C62828"));
            btnLogout.setTextColor(Color.WHITE);
            btnLogout.setOnClickListener(v -> logout(this));
            parent.addView(btnLogout);
        }
    }

    private void applyPillStyle(TextView tv, int bgColor, int textColor) {
        if (tv == null) return;
        float radius = 12f * getResources().getDisplayMetrics().density;
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(bgColor);
        bg.setCornerRadius(radius);
        tv.setBackground(bg);
        tv.setTextColor(textColor);
    }

    private void updateStatusUi() {
        if (tvAccountStatusBadge != null) {
            if (targetIsActive == 1) {
                tvAccountStatusBadge.setText("Account Status: ACTIVE");
                applyPillStyle(tvAccountStatusBadge, Color.parseColor("#E8F5E9"), Color.parseColor("#1B5E20"));
            } else {
                tvAccountStatusBadge.setText("Account Status: INACTIVE (Login Blocked)");
                applyPillStyle(tvAccountStatusBadge, Color.parseColor("#FFEBEE"), Color.parseColor("#B71C1C"));
            }
        }

        if (btnToggleOfficerStatus != null) {
            boolean showForAdmin = "admin".equals(currentRole) && "officer".equals(targetRole) && currentUserId != targetUserId;
            btnToggleOfficerStatus.setVisibility(showForAdmin ? View.VISIBLE : View.GONE);
            if (showForAdmin) {
                if (targetIsActive == 1) {
                    btnToggleOfficerStatus.setText("Deactivate Officer");
                    btnToggleOfficerStatus.setBackgroundColor(Color.parseColor("#C62828"));
                } else {
                    btnToggleOfficerStatus.setText("Activate Officer");
                    btnToggleOfficerStatus.setBackgroundColor(Color.parseColor("#00695C"));
                }
            }
        }
    }

    private void confirmToggleOfficerStatus() {
        int nextStatus = targetIsActive == 1 ? 0 : 1;
        String actionWord = nextStatus == 0 ? "deactivate" : "activate";
        String msg = nextStatus == 0
                ? "This officer will no longer be able to log in, while past orders and pharmacies stay safe. Continue?"
                : "Allow this officer to log in again?";

        new AlertDialog.Builder(this)
                .setTitle(nextStatus == 0 ? "Deactivate Officer?" : "Activate Officer?")
                .setMessage(msg)
                .setPositiveButton("Yes, " + actionWord, (d, w) -> sendToggleOfficerStatus(nextStatus))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void sendToggleOfficerStatus(int nextStatus) {
        JSONObject payload = new JSONObject();
        try {
            payload.put("role", currentRole);
            payload.put("officer_id", targetUserId);
            payload.put("is_active", nextStatus);
        } catch (JSONException e) {
            Toast.makeText(this, "Failed to build request", Toast.LENGTH_SHORT).show();
            return;
        }

        if (btnToggleOfficerStatus != null) {
            btnToggleOfficerStatus.setEnabled(false);
        }

        JsonObjectRequest req = new JsonObjectRequest(
                Request.Method.POST,
                TOGGLE_OFFICER_STATUS_URL,
                payload,
                response -> {
                    if (btnToggleOfficerStatus != null) {
                        btnToggleOfficerStatus.setEnabled(true);
                    }
                    boolean err = response.optBoolean("error", true);
                    String message = response.optString("message", "Updated");
                    Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
                    if (!err) {
                        targetIsActive = response.optInt("is_active", nextStatus);
                        updateStatusUi();
                        setResult(RESULT_OK);
                    }
                },
                error -> {
                    if (btnToggleOfficerStatus != null) {
                        btnToggleOfficerStatus.setEnabled(true);
                    }
                    Toast.makeText(this, "Network error updating status", Toast.LENGTH_SHORT).show();
                }
        );

        req.setRetryPolicy(new DefaultRetryPolicy(15000, 0, DefaultRetryPolicy.DEFAULT_BACKOFF_MULT));
        Volley.newRequestQueue(this).add(req);
    }

    private void bindBasicUser(int id, String name, String username, String phone, String role,
                               int customers, int orders, String paid, String due) {
        String displayName = (name == null || name.trim().isEmpty()) ? "User #" + id : name.trim();
        String displayRole = (role == null || role.trim().isEmpty()) ? "OFFICER" : role.trim().toUpperCase(Locale.ROOT);
        String displayUsername = (username == null || username.trim().isEmpty()) ? "N/A" : username.trim();
        String displayPhone = (phone == null || phone.trim().isEmpty()) ? "N/A" : phone.trim();
        String displayPaid = (paid == null || paid.trim().isEmpty()) ? "0.00" : paid.trim();
        String displayDue = (due == null || due.trim().isEmpty()) ? "0.00" : due.trim();

        targetRole = displayRole.toLowerCase(Locale.ROOT);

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
                .appendQueryParameter("requester_id", String.valueOf(currentUserId))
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
                            targetIsActive = userObj.optInt("is_active", 1);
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
                            updateStatusUi();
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

                        bindAdminHandoverSummary(
                                obj.optJSONObject("handover_summary"),
                                obj.optJSONArray("recent_handovers")
                        );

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

    private void bindAdminHandoverSummary(JSONObject summary, JSONArray recentArr) {
        if (cardAdminHandover == null || summary == null) return;
        cardAdminHandover.setVisibility(View.VISIBLE);

        String collected = summary.optString("total_collected", "0.00");
        String received = summary.optString("total_received", "0.00");
        String pending = summary.optString("pending_handover", "0.00");

        double pendingVal = 0.0;
        try {
            pendingVal = Double.parseDouble(pending);
        } catch (Exception ignored) {
        }

        tvHandoverPending.setText("Total Pending Handover: ৳ " + pending);
        tvHandoverPending.setTextColor(Color.parseColor(pendingVal <= 0.009 ? "#00695C" : "#C62828"));
        tvHandoverBreakdown.setText("Collected: ৳ " + collected + " | Received: ৳ " + received);

        if (tvHandoverRecentList != null) {
            if (recentArr == null || recentArr.length() == 0) {
                tvHandoverRecentList.setVisibility(View.GONE);
            } else {
                StringBuilder sb = new StringBuilder("Recent Handovers:\n");
                for (int i = 0; i < recentArr.length(); i++) {
                    JSONObject h = recentArr.optJSONObject(i);
                    if (h == null) continue;
                    int ordId = h.optInt("order_id", 0);
                    double amt = h.optDouble("amount", 0.0);
                    String dt = h.optString("created_at", "");
                    String note = h.optString("note", "").trim();
                    if ("null".equalsIgnoreCase(note)) note = "";
                    sb.append(String.format(Locale.US, "• #ORD-%d: ৳ %.2f (%s)", ordId, amt, dt));
                    if (!note.isEmpty()) sb.append(" — ").append(note);
                    if (i < recentArr.length() - 1) sb.append("\n");
                }
                tvHandoverRecentList.setText(sb.toString());
                tvHandoverRecentList.setVisibility(View.VISIBLE);
            }
        }
    }

    public static void logout(Activity activity) {
        if (activity == null) return;
        new AlertDialog.Builder(activity)
                .setTitle("Logout?")
                .setMessage("Are you sure you want to log out of your account?")
                .setPositiveButton("Logout", (d, w) -> {
                    SharedPreferences prefs = activity.getSharedPreferences(Login_Activity.PREF_NAME, Context.MODE_PRIVATE);
                    prefs.edit().clear().apply();

                    Intent intent = new Intent(activity, Login_Activity.class);
                    intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    activity.startActivity(intent);
                    activity.finish();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}