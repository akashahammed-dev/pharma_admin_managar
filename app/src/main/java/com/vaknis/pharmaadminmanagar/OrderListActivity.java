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
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.android.volley.DefaultRetryPolicy;
import com.android.volley.Request;
import com.android.volley.toolbox.StringRequest;
import com.android.volley.toolbox.Volley;
import com.google.android.material.button.MaterialButton;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class OrderListActivity extends AppCompatActivity {

    private static final String TAG = "ORDER_LIST";
    private static final String GET_ORDERS_URL = "http://192.168.0.193:8888/api/pharma/get_orders.php";

    private static class OrderModel {
        final int orderId;
        final String businessName;
        final String officerName;
        final String dateTime;
        final String status;
        final double grandTotal;
        final double paid;
        final double due;

        OrderModel(int orderId, String businessName, String officerName, String dateTime, String status,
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

    private interface OnOrderClickListener {
        void onOrderClick(OrderModel order);
    }

    private RecyclerView rvOrders;
    private TextView tvEmptyOrders, tvOrderCountSubtitle;
    private MaterialButton btnNewOrder;
    private final List<OrderModel> orderList = new ArrayList<>();
    private OrderAdapter adapter;

    private int currentUserId = -1;
    private String currentRole = "";
    private boolean isAdmin = false;

    private final ActivityResultLauncher<Intent> subScreenLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK) {
                    setResult(RESULT_OK);
                    fetchOrders();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_order_list);

        SharedPreferences prefs = getSharedPreferences(Login_Activity.PREF_NAME, Context.MODE_PRIVATE);
        currentUserId = prefs.getInt(Login_Activity.KEY_USER_ID, -1);
        currentRole = prefs.getString(Login_Activity.KEY_ROLE, "").trim().toLowerCase(Locale.ROOT);
        isAdmin = "admin".equals(currentRole);

        rvOrders = findViewById(R.id.rvOrders);
        tvEmptyOrders = findViewById(R.id.tvEmptyOrders);
        tvOrderCountSubtitle = findViewById(R.id.tvOrderCountSubtitle);
        btnNewOrder = findViewById(R.id.btnNewOrder);

        rvOrders.setLayoutManager(new LinearLayoutManager(this));
        adapter = new OrderAdapter(orderList, isAdmin, order -> {
            Intent intent = new Intent(OrderListActivity.this, OrderDetailsActivity.class);
            intent.putExtra(OrderDetailsActivity.EXTRA_ORDER_ID, order.orderId);
            subScreenLauncher.launch(intent);
        });
        rvOrders.setAdapter(adapter);

        btnNewOrder.setOnClickListener(v -> {
            Intent intent = new Intent(OrderListActivity.this, OrderDueActivity.class);
            subScreenLauncher.launch(intent);
        });

        fetchOrders();
    }

    private void fetchOrders() {
        String url = Uri.parse(GET_ORDERS_URL).buildUpon()
                .appendQueryParameter("user_id", String.valueOf(currentUserId))
                .appendQueryParameter("role", currentRole)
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
                            Toast.makeText(this, obj.optString("message", "Failed to load orders"), Toast.LENGTH_SHORT).show();
                            return;
                        }

                        orderList.clear();
                        JSONArray arr = obj.optJSONArray("orders");
                        if (arr != null) {
                            for (int i = 0; i < arr.length(); i++) {
                                JSONObject o = arr.getJSONObject(i);
                                orderList.add(new OrderModel(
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

                        adapter.notifyDataSetChanged();
                        tvOrderCountSubtitle.setText(orderList.size() + " orders found");
                        tvEmptyOrders.setVisibility(orderList.isEmpty() ? View.VISIBLE : View.GONE);

                    } catch (JSONException e) {
                        Log.e(TAG, "Order list JSON error: " + response, e);
                        Toast.makeText(this, "Invalid server response", Toast.LENGTH_SHORT).show();
                    }
                },
                err -> Toast.makeText(this, "Network error loading orders", Toast.LENGTH_SHORT).show()
        );

        req.setRetryPolicy(new DefaultRetryPolicy(15000, 0, DefaultRetryPolicy.DEFAULT_BACKOFF_MULT));
        Volley.newRequestQueue(this).add(req);
    }

    private static class OrderAdapter extends RecyclerView.Adapter<OrderAdapter.OrderVH> {
        private final List<OrderModel> items;
        private final boolean showOfficer;
        private final OnOrderClickListener clickListener;

        OrderAdapter(List<OrderModel> items, boolean showOfficer, OnOrderClickListener clickListener) {
            this.items = items;
            this.showOfficer = showOfficer;
            this.clickListener = clickListener;
        }

        @NonNull
        @Override
        public OrderVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_order, parent, false);
            return new OrderVH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull OrderVH holder, int position) {
            OrderModel item = items.get(position);
            holder.tvBusinessName.setText(item.businessName);
            holder.tvOrderIdBadge.setText("#ORD-" + item.orderId);

            String meta = item.dateTime + " • " + item.status;
            if (showOfficer && item.officerName != null && !item.officerName.trim().isEmpty()) {
                meta = meta + " • Officer: " + item.officerName.trim();
            }
            holder.tvMeta.setText(meta);

            holder.tvGrandTotal.setText(String.format(Locale.US, "৳ %.2f", item.grandTotal));
            holder.tvPaid.setText(String.format(Locale.US, "৳ %.2f", item.paid));

            if (item.due <= 0.009) {
                holder.tvDue.setText("Payment Complete");
                holder.tvDue.setTextColor(Color.parseColor("#00695C"));
            } else {
                holder.tvDue.setText(String.format(Locale.US, "৳ %.2f", item.due));
                holder.tvDue.setTextColor(Color.parseColor("#C62828"));
            }

            holder.itemView.setOnClickListener(v -> {
                int pos = holder.getAdapterPosition();
                if (pos != RecyclerView.NO_POSITION && clickListener != null) {
                    clickListener.onOrderClick(items.get(pos));
                }
            });
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        static class OrderVH extends RecyclerView.ViewHolder {
            final TextView tvBusinessName, tvOrderIdBadge, tvMeta, tvGrandTotal, tvPaid, tvDue;

            OrderVH(@NonNull View itemView) {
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