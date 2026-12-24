package com.vaknis.pharmaadminmanagar;

import android.app.DatePickerDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.cardview.widget.CardView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.android.volley.DefaultRetryPolicy;
import com.android.volley.Request;
import com.android.volley.RequestQueue;
import com.android.volley.toolbox.StringRequest;
import com.android.volley.toolbox.Volley;
import com.google.android.material.button.MaterialButton;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    private static final String TAG = "MAIN_DASHBOARD";
    private static final String DASHBOARD_URL = "http://192.168.0.193:8888/api/pharma/get_dashboard.php";
    private static final String GET_ORDERS_URL = "http://192.168.0.193:8888/api/pharma/get_orders.php";

    private static final String[] PERIOD_LABELS = {
            "Today",
            "Last 7 Days",
            "Last 14 Days",
            "Last 30 Days",
            "All Time",
            "Custom Range"
    };
    private static final String[] PERIOD_KEYS = {
            "today",
            "7days",
            "14days",
            "30days",
            "all",
            "custom"
    };

    private SwipeRefreshLayout swipeRefreshLayout;
    private TextView tvGreeting, tvTodaySales, tvTodayOrders, tvTotalCustomers, tvTotalDue, tvEmptyOrders, tvViewAll;
    private TextView tvSalesLabel, tvOrdersLabel, tvDueLabel;
    private CardView btnAddMedicine, btnManageOfficers, btnAddCustomer, btnNewOrder;
    private RecyclerView rvRecentOrders;

    private Spinner spDashboardPeriod;
    private MaterialButton btnCustomDateRange;
    private String selectedPeriodKey = "today";
    private String selectedPeriodLabel = "Today";
    private String customStartDate = "";
    private String customEndDate = "";
    private boolean isFirstSpinnerSelection = true;

    private final List<RecentOrderItem> recentOrders = new ArrayList<>();
    private RecentOrderAdapter recentAdapter;

    private int currentUserId = -1;
    private String currentRole = "";
    private String currentName = "";
    private boolean isAdmin = false;

    private static class RecentOrderItem {
        final int orderId;
        final String businessName;
        final String officerName;
        final String dateTime;
        final String status;
        final double grandTotal;
        final double paid;
        final double due;

        RecentOrderItem(int orderId, String businessName, String officerName, String dateTime, String status,
                        double grandTotal, double paid, double due) {
            this.orderId = orderId;
            this.businessName = businessName;
            this.officerName = officerName;
            this.dateTime = dateTime;
            this.status = status;
            this.grandTotal = grandTotal;
            this.paid = paid;
            this.due = due;
        }
    }

    private final ActivityResultLauncher<Intent> subScreenLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK) {
                    refreshAllDashboard();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        SharedPreferences prefs = getSharedPreferences(Login_Activity.PREF_NAME, Context.MODE_PRIVATE);
        currentUserId = prefs.getInt(Login_Activity.KEY_USER_ID, -1);
        currentRole = prefs.getString(Login_Activity.KEY_ROLE, "").trim().toLowerCase(Locale.ROOT);
        currentName = prefs.getString("user_name", "");
        isAdmin = "admin".equals(currentRole);

        if (currentUserId <= 0) {
            redirectToLogin();
            return;
        }

        swipeRefreshLayout = findViewById(R.id.swipeRefreshLayout);
        tvGreeting = findViewById(R.id.tvGreeting);
        tvTodaySales = findViewById(R.id.tvTodaySales);
        tvTodayOrders = findViewById(R.id.tvTodayOrders);
        tvTotalCustomers = findViewById(R.id.tvTotalCustomers);
        tvTotalDue = findViewById(R.id.tvTotalDue);
        tvEmptyOrders = findViewById(R.id.tvEmptyOrders);
        tvViewAll = findViewById(R.id.tvViewAll);

        tvSalesLabel = findSiblingLabel(tvTodaySales, tvTodaySales);
        tvOrdersLabel = findSiblingLabel(tvTodayOrders, tvTodayOrders);
        tvDueLabel = findSiblingLabel(tvTotalDue, tvTotalDue);

        btnAddMedicine = findViewById(R.id.btnAddMedicine);
        btnManageOfficers = findViewById(R.id.btnManageOfficers);
        btnAddCustomer = findViewById(R.id.btnAddCustomer);
        btnNewOrder = findViewById(R.id.btnNewOrder);

        setupHeaderProfileClick();

        setupDashboardPeriodControls();
        updateOverviewLabels();

        rvRecentOrders = findViewById(R.id.rvRecentOrders);
        if (rvRecentOrders != null) {
            int sidePad = (int) (14 * getResources().getDisplayMetrics().density);
            rvRecentOrders.setPadding(sidePad, rvRecentOrders.getPaddingTop(), sidePad, rvRecentOrders.getPaddingBottom());
            rvRecentOrders.setClipToPadding(false);
            rvRecentOrders.setLayoutManager(new LinearLayoutManager(this));
            recentAdapter = new RecentOrderAdapter(recentOrders, isAdmin, order -> {
                Intent intent = new Intent(MainActivity.this, OrderDetailsActivity.class);
                intent.putExtra(OrderDetailsActivity.EXTRA_ORDER_ID, order.orderId);
                subScreenLauncher.launch(intent);
            });
            rvRecentOrders.setAdapter(recentAdapter);
        }

        applyRolePermissions();

        if (swipeRefreshLayout != null) {
            swipeRefreshLayout.setOnRefreshListener(this::refreshAllDashboard);
        }

        if (btnAddCustomer != null) {
            btnAddCustomer.setOnClickListener(v -> {
                Intent intent = new Intent(MainActivity.this, AddCustomerActivity.class);
                subScreenLauncher.launch(intent);
            });
        }

        if (btnNewOrder != null) {
            btnNewOrder.setOnClickListener(v -> {
                Intent intent = new Intent(MainActivity.this, OrderListActivity.class);
                subScreenLauncher.launch(intent);
            });
        }

        if (tvViewAll != null) {
            tvViewAll.setOnClickListener(v -> {
                Intent intent = new Intent(MainActivity.this, OrderListActivity.class);
                subScreenLauncher.launch(intent);
            });
        }

        if (btnAddMedicine != null) {
            btnAddMedicine.setOnClickListener(v -> {
                Intent intent = new Intent(MainActivity.this, AddMedicineActivity.class);
                subScreenLauncher.launch(intent);
            });
        }

        if (btnManageOfficers != null) {
            btnManageOfficers.setOnClickListener(v -> {
                Intent intent = new Intent(MainActivity.this, UsersListActivity.class);
                startActivity(intent);
            });
        }

        refreshAllDashboard();
    }

    private void openOwnProfileDetails() {
        String displayName = (currentName == null || currentName.trim().isEmpty())
                ? currentRole.toUpperCase(Locale.ROOT)
                : currentName.trim();

        Intent intent = new Intent(MainActivity.this, UserDetailsActivity.class);
        intent.putExtra(UserDetailsActivity.EXTRA_USER_ID, currentUserId);
        intent.putExtra(UserDetailsActivity.EXTRA_USER_NAME, displayName);
        intent.putExtra(UserDetailsActivity.EXTRA_USER_ROLE, currentRole);
        startActivity(intent);
    }

    private void setupHeaderProfileClick() {
        if (tvGreeting == null) return;
        View.OnClickListener openProfile = v -> openOwnProfileDetails();
        tvGreeting.setOnClickListener(openProfile);

        if (tvGreeting.getParent() instanceof ViewGroup) {
            ViewGroup headerParent = (ViewGroup) tvGreeting.getParent();
            headerParent.setClickable(true);
            headerParent.setFocusable(true);
            headerParent.setOnClickListener(openProfile);

            if (headerParent.findViewWithTag("profile_pill_badge") == null) {
                float density = getResources().getDisplayMetrics().density;
                TextView badge = new TextView(this);
                badge.setTag("profile_pill_badge");
                badge.setText("Account ›");
                badge.setTextSize(12f);
                badge.setTextColor(Color.WHITE);
                badge.setBackgroundColor(Color.parseColor("#33FFFFFF"));
                badge.setPadding(
                        (int) (10 * density),
                        (int) (4 * density),
                        (int) (10 * density),
                        (int) (4 * density)
                );
                badge.setOnClickListener(openProfile);

                if (headerParent instanceof LinearLayout) {
                    ((LinearLayout) headerParent).setOrientation(LinearLayout.VERTICAL);
                }
                headerParent.addView(badge);
            }
        }
    }

    private void redirectToLogin() {
        SharedPreferences prefs = getSharedPreferences(Login_Activity.PREF_NAME, Context.MODE_PRIVATE);
        prefs.edit().clear().apply();

        Intent intent = new Intent(MainActivity.this, Login_Activity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    private TextView findSiblingLabel(TextView valueView, TextView excludeView) {
        if (valueView == null || !(valueView.getParent() instanceof ViewGroup)) return null;
        ViewGroup parent = (ViewGroup) valueView.getParent();
        for (int i = 0; i < parent.getChildCount(); i++) {
            View child = parent.getChildAt(i);
            if (child instanceof TextView && child != excludeView) {
                return (TextView) child;
            }
        }
        return null;
    }

    private void updateOverviewLabels() {
        String prefix = "custom".equals(selectedPeriodKey) && !customStartDate.isEmpty() && !customEndDate.isEmpty()
                ? customStartDate + " - " + customEndDate
                : selectedPeriodLabel;

        if (tvSalesLabel != null) tvSalesLabel.setText(prefix + " Sales");
        if (tvOrdersLabel != null) tvOrdersLabel.setText(prefix + " Orders");
        if (tvDueLabel != null) {
            tvDueLabel.setText("all".equals(selectedPeriodKey) ? "Total Due" : prefix + " Due");
        }
    }

    private void setupDashboardPeriodControls() {
        if (tvTodaySales == null || !(tvTodaySales.getParent() instanceof ViewGroup)) return;
        ViewGroup salesParent = (ViewGroup) tvTodaySales.getParent();
        ViewGroup targetContainer = salesParent;
        int insertIndex = 0;

        if (salesParent.getParent() instanceof ViewGroup) {
            ViewGroup gridGroup = (ViewGroup) salesParent.getParent();
            if (gridGroup.getParent() instanceof LinearLayout) {
                LinearLayout outer = (LinearLayout) gridGroup.getParent();
                int idx = outer.indexOfChild(gridGroup);
                if (idx >= 0) {
                    targetContainer = outer;
                    insertIndex = idx;
                }
            }
        }

        float density = getResources().getDisplayMetrics().density;
        int padH = (int) (14 * density);
        int padB = (int) (10 * density);

        LinearLayout filterRow = new LinearLayout(this);
        filterRow.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        filterRow.setPadding(padH, 0, padH, padB);
        filterRow.setLayoutParams(rowLp);

        spDashboardPeriod = new Spinner(this);
        spDashboardPeriod.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (int) (46 * density)
        ));

        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, PERIOD_LABELS);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spDashboardPeriod.setAdapter(adapter);

        btnCustomDateRange = new MaterialButton(this);
        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (int) (44 * density)
        );
        btnLp.topMargin = (int) (6 * density);
        btnCustomDateRange.setLayoutParams(btnLp);
        btnCustomDateRange.setText("Pick Dates");
        btnCustomDateRange.setAllCaps(false);
        btnCustomDateRange.setVisibility(View.GONE);
        btnCustomDateRange.setOnClickListener(v -> openStartDatePicker());

        MaterialButton btnInventory = new MaterialButton(this);
        LinearLayout.LayoutParams invLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (int) (44 * density)
        );
        invLp.topMargin = (int) (6 * density);
        btnInventory.setLayoutParams(invLp);
        btnInventory.setText(isAdmin ? "Manage Inventory / Add Stock" : "View Medicine Stock");
        btnInventory.setAllCaps(false);
        btnInventory.setBackgroundColor(Color.parseColor("#311B92"));
        btnInventory.setTextColor(Color.WHITE);
        btnInventory.setOnClickListener(v ->
                startActivity(new Intent(MainActivity.this, InventoryActivity.class)));

        filterRow.addView(spDashboardPeriod);
        filterRow.addView(btnCustomDateRange);
        filterRow.addView(btnInventory);

        if (isAdmin) {
            MaterialButton btnDownloadReport = new MaterialButton(this);
            LinearLayout.LayoutParams repLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    (int) (44 * density)
            );
            repLp.topMargin = (int) (6 * density);
            btnDownloadReport.setLayoutParams(repLp);
            btnDownloadReport.setText("Download CSV Report");
            btnDownloadReport.setAllCaps(false);
            btnDownloadReport.setBackgroundColor(Color.parseColor("#00695C"));
            btnDownloadReport.setTextColor(Color.WHITE);
            btnDownloadReport.setOnClickListener(v -> showDownloadReportDialog());
            filterRow.addView(btnDownloadReport);
        }

        targetContainer.addView(filterRow, insertIndex);

        spDashboardPeriod.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parentView, View view, int position, long id) {
                if (position < 0 || position >= PERIOD_KEYS.length) return;
                selectedPeriodKey = PERIOD_KEYS[position];
                selectedPeriodLabel = PERIOD_LABELS[position];
                updateOverviewLabels();

                if ("custom".equals(selectedPeriodKey)) {
                    btnCustomDateRange.setVisibility(View.VISIBLE);
                    if (customStartDate.isEmpty() || customEndDate.isEmpty()) {
                        openStartDatePicker();
                        return;
                    }
                } else {
                    btnCustomDateRange.setVisibility(View.GONE);
                }

                if (isFirstSpinnerSelection) {
                    isFirstSpinnerSelection = false;
                    return;
                }
                fetchDashboardData();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parentView) {
            }
        });
    }

    private void showDownloadReportDialog() {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        final String[] startDate = {customStartDate.isEmpty() ? sdf.format(new Date()) : customStartDate};
        final String[] endDate = {customEndDate.isEmpty() ? sdf.format(new Date()) : customEndDate};

        final List<Integer> officerIds = new ArrayList<>();
        final List<String> officerNames = new ArrayList<>();
        officerIds.add(0);
        officerNames.add("All Officers");

        float density = getResources().getDisplayMetrics().density;
        int pad = (int) (16 * density);

        LinearLayout dialogLayout = new LinearLayout(this);
        dialogLayout.setOrientation(LinearLayout.VERTICAL);
        dialogLayout.setPadding(pad, pad, pad, pad / 2);

        TextView tvOfficerLbl = new TextView(this);
        tvOfficerLbl.setText("Select Officer");
        tvOfficerLbl.setTextColor(Color.parseColor("#333333"));
        dialogLayout.addView(tvOfficerLbl);

        Spinner spOfficer = new Spinner(this);
        ArrayAdapter<String> officerAdapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item, officerNames);
        officerAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spOfficer.setAdapter(officerAdapter);
        dialogLayout.addView(spOfficer);

        MaterialButton btnStart = new MaterialButton(this);
        btnStart.setText("Start Date: " + startDate[0]);
        btnStart.setAllCaps(false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = (int) (10 * density);
        btnStart.setLayoutParams(lp);
        dialogLayout.addView(btnStart);

        MaterialButton btnEnd = new MaterialButton(this);
        btnEnd.setText("End Date: " + endDate[0]);
        btnEnd.setAllCaps(false);
        btnEnd.setLayoutParams(lp);
        dialogLayout.addView(btnEnd);

        btnStart.setOnClickListener(v -> {
            Calendar cal = Calendar.getInstance();
            new DatePickerDialog(this, (view, y, m, d) -> {
                startDate[0] = String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d);
                btnStart.setText("Start Date: " + startDate[0]);
            }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show();
        });

        btnEnd.setOnClickListener(v -> {
            Calendar cal = Calendar.getInstance();
            new DatePickerDialog(this, (view, y, m, d) -> {
                endDate[0] = String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d);
                btnEnd.setText("End Date: " + endDate[0]);
            }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show();
        });

        String officersUrl = "http://192.168.0.193:8888/api/pharma/get_officers_simple.php";
        StringRequest req = new StringRequest(Request.Method.GET, officersUrl, response -> {
            try {
                String clean = response.trim();
                int idx = clean.indexOf("{");
                if (idx > 0) clean = clean.substring(idx);
                JSONObject obj = new JSONObject(clean);
                JSONArray arr = obj.optJSONArray("officers");
                if (arr != null) {
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject o = arr.getJSONObject(i);
                        officerIds.add(o.optInt("id", 0));
                        officerNames.add(o.optString("name", "Officer"));
                    }
                    officerAdapter.notifyDataSetChanged();
                }
            } catch (Exception ignored) {
            }
        }, err -> { });
        Volley.newRequestQueue(this).add(req);

        new AlertDialog.Builder(this)
                .setTitle("Download CSV Report")
                .setView(dialogLayout)
                .setPositiveButton("Download", (d, w) -> {
                    int pos = spOfficer.getSelectedItemPosition();
                    int selectedId = (pos >= 0 && pos < officerIds.size()) ? officerIds.get(pos) : 0;
                    String selectedLabel = (pos >= 0 && pos < officerNames.size()) ? officerNames.get(pos) : "All Officers";
                    ReportExportHelper.downloadCsvReport(this, selectedId, selectedLabel, startDate[0], endDate[0]);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void openStartDatePicker() {
        Calendar cal = Calendar.getInstance();
        new DatePickerDialog(this, (view, year, month, dayOfMonth) -> {
            customStartDate = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, dayOfMonth);
            openEndDatePicker(year, month, dayOfMonth);
        }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show();
    }

    private void openEndDatePicker(int startY, int startM, int startD) {
        Calendar cal = Calendar.getInstance();
        cal.set(startY, startM, startD);
        new DatePickerDialog(this, (view, year, month, dayOfMonth) -> {
            customEndDate = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, dayOfMonth);
            btnCustomDateRange.setText(customStartDate + " → " + customEndDate);
            updateOverviewLabels();
            fetchDashboardData();
        }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshAllDashboard();
    }

    private void applyRolePermissions() {
        if (btnAddMedicine != null) {
            btnAddMedicine.setVisibility(isAdmin ? View.VISIBLE : View.GONE);
        }
        if (btnManageOfficers != null) {
            btnManageOfficers.setVisibility(isAdmin ? View.VISIBLE : View.GONE);
        }
    }

    private void refreshAllDashboard() {
        fetchDashboardData();
        fetchRecentOrders();
    }

    private void fetchDashboardData() {
        if (currentUserId <= 0) {
            if (swipeRefreshLayout != null) swipeRefreshLayout.setRefreshing(false);
            return;
        }

        Uri.Builder builder = Uri.parse(DASHBOARD_URL).buildUpon()
                .appendQueryParameter("user_id", String.valueOf(currentUserId))
                .appendQueryParameter("role", currentRole)
                .appendQueryParameter("period", selectedPeriodKey);

        if ("custom".equals(selectedPeriodKey) && !customStartDate.isEmpty() && !customEndDate.isEmpty()) {
            builder.appendQueryParameter("start_date", customStartDate)
                    .appendQueryParameter("end_date", customEndDate);
        }

        StringRequest request = new StringRequest(
                Request.Method.GET,
                builder.build().toString(),
                response -> {
                    if (swipeRefreshLayout != null) swipeRefreshLayout.setRefreshing(false);

                    String cleanJson = response == null ? "" : response.trim();
                    int start = cleanJson.indexOf("{");
                    if (start > 0) cleanJson = cleanJson.substring(start);

                    try {
                        JSONObject obj = new JSONObject(cleanJson);
                        if (obj.optBoolean("error", true)) {
                            Toast.makeText(this, obj.optString("message", "Failed to load dashboard"), Toast.LENGTH_SHORT).show();
                            return;
                        }

                        String name = obj.optString("name", currentName);
                        currentName = name;
                        String sales = obj.optString("today_sales", "0.00");
                        int orders = obj.optInt("today_orders", 0);
                        int totalCustomers = obj.optInt("total_customers", 0);
                        String due = obj.optString("total_due", "0.00");

                        if (tvGreeting != null) {
                            String displayName = name.isEmpty() ? currentRole : name;
                            tvGreeting.setText("Welcome, " + displayName);
                        }
                        updateOverviewLabels();
                        if (tvTodaySales != null) tvTodaySales.setText("৳ " + sales);
                        if (tvTodayOrders != null) tvTodayOrders.setText(String.valueOf(orders));
                        if (tvTotalCustomers != null) tvTotalCustomers.setText(String.valueOf(totalCustomers));
                        if (tvTotalDue != null) tvTotalDue.setText("৳ " + due);

                    } catch (JSONException e) {
                        Log.e(TAG, "Dashboard JSON error: " + response, e);
                        Toast.makeText(this, "Invalid server response", Toast.LENGTH_SHORT).show();
                    }
                },
                error -> {
                    if (swipeRefreshLayout != null) swipeRefreshLayout.setRefreshing(false);
                    Log.e(TAG, "Dashboard Volley error", error);
                }
        );

        request.setRetryPolicy(new DefaultRetryPolicy(15000, 0, DefaultRetryPolicy.DEFAULT_BACKOFF_MULT));
        RequestQueue queue = Volley.newRequestQueue(this);
        queue.add(request);
    }

    private void fetchRecentOrders() {
        if (currentUserId <= 0 || recentAdapter == null) return;

        String url = Uri.parse(GET_ORDERS_URL).buildUpon()
                .appendQueryParameter("user_id", String.valueOf(currentUserId))
                .appendQueryParameter("role", currentRole)
                .build()
                .toString();

        StringRequest request = new StringRequest(
                Request.Method.GET,
                url,
                response -> {
                    String cleanJson = response == null ? "" : response.trim();
                    int start = cleanJson.indexOf("{");
                    if (start > 0) cleanJson = cleanJson.substring(start);

                    try {
                        JSONObject obj = new JSONObject(cleanJson);
                        if (obj.optBoolean("error", true)) return;

                        recentOrders.clear();
                        JSONArray arr = obj.optJSONArray("orders");
                        if (arr != null) {
                            int limit = Math.min(arr.length(), 5);
                            for (int i = 0; i < limit; i++) {
                                JSONObject o = arr.getJSONObject(i);
                                recentOrders.add(new RecentOrderItem(
                                        o.optInt("order_id", 0),
                                        o.optString("business_name", "Unknown Pharmacy"),
                                        o.optString("officer_name", ""),
                                        o.optString("date_time", ""),
                                        o.optString("status", "Active"),
                                        o.optDouble("grand_total", 0.0),
                                        o.optDouble("paid", 0.0),
                                        o.optDouble("due", 0.0)
                                ));
                            }
                        }

                        recentAdapter.notifyDataSetChanged();
                        if (tvEmptyOrders != null) {
                            tvEmptyOrders.setVisibility(recentOrders.isEmpty() ? View.VISIBLE : View.GONE);
                        }

                    } catch (JSONException e) {
                        Log.e(TAG, "Recent orders JSON error: " + response, e);
                    }
                },
                error -> Log.e(TAG, "Recent orders Volley error", error)
        );

        request.setRetryPolicy(new DefaultRetryPolicy(15000, 0, DefaultRetryPolicy.DEFAULT_BACKOFF_MULT));
        Volley.newRequestQueue(this).add(request);
    }

    private interface OnRecentOrderClick {
        void onClick(RecentOrderItem item);
    }

    private static class RecentOrderAdapter extends RecyclerView.Adapter<RecentOrderAdapter.RecentVH> {
        private final List<RecentOrderItem> items;
        private final boolean showOfficer;
        private final OnRecentOrderClick clickListener;

        RecentOrderAdapter(List<RecentOrderItem> items, boolean showOfficer, OnRecentOrderClick clickListener) {
            this.items = items;
            this.showOfficer = showOfficer;
            this.clickListener = clickListener;
        }

        @NonNull
        @Override
        public RecentVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_order, parent, false);
            return new RecentVH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull RecentVH holder, int position) {
            RecentOrderItem item = items.get(position);
            if (holder.tvBusinessName != null) holder.tvBusinessName.setText(item.businessName);
            if (holder.tvOrderIdBadge != null) holder.tvOrderIdBadge.setText("#ORD-" + item.orderId);

            String metaText = item.dateTime + " • " + item.status;
            if (showOfficer && item.officerName != null && !item.officerName.trim().isEmpty()) {
                metaText = metaText + " • Officer: " + item.officerName.trim();
            }
            if (holder.tvMeta != null) holder.tvMeta.setText(metaText);

            if (holder.tvGrandTotal != null) {
                holder.tvGrandTotal.setText(String.format(Locale.US, "৳ %.2f", item.grandTotal));
            }
            if (holder.tvPaid != null) {
                holder.tvPaid.setText(String.format(Locale.US, "৳ %.2f", item.paid));
            }
            if (holder.tvDue != null) {
                if (item.due <= 0.009) {
                    holder.tvDue.setText("Payment Complete");
                    holder.tvDue.setTextColor(Color.parseColor("#00695C"));
                } else {
                    holder.tvDue.setText(String.format(Locale.US, "৳ %.2f", item.due));
                    holder.tvDue.setTextColor(Color.parseColor("#C62828"));
                }
            }

            holder.itemView.setOnClickListener(v -> {
                int pos = holder.getAdapterPosition();
                if (pos != RecyclerView.NO_POSITION && clickListener != null) {
                    clickListener.onClick(items.get(pos));
                }
            });
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        static class RecentVH extends RecyclerView.ViewHolder {
            final TextView tvBusinessName, tvOrderIdBadge, tvMeta, tvGrandTotal, tvPaid, tvDue;

            RecentVH(@NonNull View itemView) {
                super(itemView);
                tvBusinessName = itemView.findViewById(R.id.tvOrderBusinessName);
                tvOrderIdBadge = itemView.findViewById(R.id.tvOrderIdBadge);
                tvMeta = itemView.findViewById(R.id.tvOrderMeta);
                tvGrandTotal = itemView.findViewById(R.id.tvOrderGrandTotal);
                tvPaid = itemView.findViewById(R.id.tvOrderPaid);
                tvDue = itemView.findViewById(R.id.tvOrderDue);
            }
        }
    }
}