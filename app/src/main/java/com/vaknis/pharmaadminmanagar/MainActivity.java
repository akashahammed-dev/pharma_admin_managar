package com.vaknis.pharmaadminmanagar;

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
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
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

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    private static final String TAG = "MAIN_DASHBOARD";
    private static final String DASHBOARD_URL = "http://192.168.0.193:8888/api/pharma/get_dashboard.php";
    private static final String GET_ORDERS_URL = "http://192.168.0.193:8888/api/pharma/get_orders.php";

    private SwipeRefreshLayout swipeRefreshLayout;
    private TextView tvGreeting, tvTodaySales, tvTodayOrders, tvTotalCustomers, tvTotalDue, tvEmptyOrders, tvViewAll;
    private CardView btnAddMedicine, btnManageOfficers, btnAddCustomer, btnNewOrder;
    private RecyclerView rvRecentOrders;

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

        swipeRefreshLayout = findViewById(R.id.swipeRefreshLayout);
        tvGreeting = findViewById(R.id.tvGreeting);
        tvTodaySales = findViewById(R.id.tvTodaySales);
        tvTodayOrders = findViewById(R.id.tvTodayOrders);
        tvTotalCustomers = findViewById(R.id.tvTotalCustomers);
        tvTotalDue = findViewById(R.id.tvTotalDue);
        tvEmptyOrders = findViewById(R.id.tvEmptyOrders);
        tvViewAll = findViewById(R.id.tvViewAll);

        btnAddMedicine = findViewById(R.id.btnAddMedicine);
        btnManageOfficers = findViewById(R.id.btnManageOfficers);
        btnAddCustomer = findViewById(R.id.btnAddCustomer);
        btnNewOrder = findViewById(R.id.btnNewOrder);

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

        String url = Uri.parse(DASHBOARD_URL).buildUpon()
                .appendQueryParameter("user_id", String.valueOf(currentUserId))
                .appendQueryParameter("role", currentRole)
                .build()
                .toString();

        StringRequest request = new StringRequest(
                Request.Method.GET,
                url,
                response -> {
                    if (swipeRefreshLayout != null) swipeRefreshLayout.setRefreshing(false);

                    String cleanJson = response == null ? "" : response.trim();
                    int start = cleanJson.indexOf("{");
                    if (start > 0) {
                        cleanJson = cleanJson.substring(start);
                    }

                    try {
                        JSONObject obj = new JSONObject(cleanJson);
                        if (obj.optBoolean("error", true)) {
                            Toast.makeText(this, obj.optString("message", "Failed to load dashboard"), Toast.LENGTH_SHORT).show();
                            return;
                        }

                        String name = obj.optString("name", currentName);
                        String todaySales = obj.optString("today_sales", "0.00");
                        int todayOrders = obj.optInt("today_orders", 0);
                        int totalCustomers = obj.optInt("total_customers", 0);
                        String totalDue = obj.optString("total_due", "0.00");

                        if (tvGreeting != null) {
                            String displayName = name.isEmpty() ? currentRole : name;
                            tvGreeting.setText("Welcome, " + displayName);
                        }
                        if (tvTodaySales != null) {
                            tvTodaySales.setText("৳ " + todaySales);
                        }
                        if (tvTodayOrders != null) {
                            tvTodayOrders.setText(String.valueOf(todayOrders));
                        }
                        if (tvTotalCustomers != null) {
                            tvTotalCustomers.setText(String.valueOf(totalCustomers));
                        }
                        if (tvTotalDue != null) {
                            tvTotalDue.setText("৳ " + totalDue);
                        }

                    } catch (JSONException e) {
                        Log.e(TAG, "Dashboard JSON error: " + response, e);
                        Toast.makeText(this, "Invalid server response", Toast.LENGTH_SHORT).show();
                    }
                },
                error -> {
                    if (swipeRefreshLayout != null) swipeRefreshLayout.setRefreshing(false);
                    String errMsg = error.getMessage() != null ? error.getMessage() : error.toString();
                    Log.e(TAG, "Dashboard Volley error: " + errMsg, error);
                }
        );

        request.setRetryPolicy(new DefaultRetryPolicy(15000, 0, DefaultRetryPolicy.DEFAULT_BACKOFF_MULT));
        RequestQueue queue = Volley.newRequestQueue(this);
        queue.add(request);
    }

    private void fetchRecentOrders() {
        if (currentUserId <= 0 || recentAdapter == null) {
            return;
        }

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
                    if (start > 0) {
                        cleanJson = cleanJson.substring(start);
                    }

                    try {
                        JSONObject obj = new JSONObject(cleanJson);
                        if (obj.optBoolean("error", true)) {
                            return;
                        }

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