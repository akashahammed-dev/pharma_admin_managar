package com.vaknis.pharmaadminmanagar;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.android.volley.DefaultRetryPolicy;
import com.android.volley.Request;
import com.android.volley.toolbox.StringRequest;
import com.android.volley.toolbox.Volley;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.textfield.TextInputEditText;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class OrderDetailsActivity extends AppCompatActivity {

    public static final String EXTRA_ORDER_ID = "extra_order_id";

    private static final String TAG = "ORDER_DETAILS";
    private static final String GET_ORDER_DETAILS_URL = "http://192.168.0.193:8888/api/pharma/get_order_details.php";
    private static final String COLLECT_DUE_URL = "http://192.168.0.193:8888/api/pharma/collect_due.php";

    private static class OrderItemRow {
        final String medicineName;
        final double mrp;
        final double discount;
        final double quantity;
        final double netPrice;
        final double totalPrice;

        OrderItemRow(String medicineName, double mrp, double discount, double quantity, double netPrice, double totalPrice) {
            this.medicineName = medicineName;
            this.mrp = mrp;
            this.discount = discount;
            this.quantity = quantity;
            this.netPrice = netPrice;
            this.totalPrice = totalPrice;
        }
    }

    private TextView tvDetailBusinessName, tvDetailOrderInfo, tvDetailOfficerName, tvDetailAddress;
    private TextView tvDetailSubTotal, tvDetailDiscount, tvDetailGrandTotal, tvDetailPaid, tvDetailDue, tvDetailNotes, tvItemsHeader;
    private MaterialCardView cardCollectDue;
    private TextInputEditText etCollectAmount;
    private MaterialButton btnCollectDue;
    private RecyclerView rvOrderItems;

    private final List<OrderItemRow> itemList = new ArrayList<>();
    private OrderItemsAdapter adapter;

    private int orderId = -1;
    private double currentDue = 0.0;
    private boolean dataChanged = false;
    private boolean isAdmin = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_order_details);

        SharedPreferences prefs = getSharedPreferences(Login_Activity.PREF_NAME, Context.MODE_PRIVATE);
        String currentRole = prefs.getString(Login_Activity.KEY_ROLE, "").trim().toLowerCase(Locale.ROOT);
        isAdmin = "admin".equals(currentRole);

        orderId = getIntent().getIntExtra(EXTRA_ORDER_ID, -1);
        if (orderId <= 0) {
            Toast.makeText(this, "Invalid order", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        tvDetailBusinessName = findViewById(R.id.tvDetailBusinessName);
        tvDetailOrderInfo = findViewById(R.id.tvDetailOrderInfo);
        tvDetailOfficerName = findViewById(R.id.tvDetailOfficerName);
        tvDetailAddress = findViewById(R.id.tvDetailAddress);
        tvDetailSubTotal = findViewById(R.id.tvDetailSubTotal);
        tvDetailDiscount = findViewById(R.id.tvDetailDiscount);
        tvDetailGrandTotal = findViewById(R.id.tvDetailGrandTotal);
        tvDetailPaid = findViewById(R.id.tvDetailPaid);
        tvDetailDue = findViewById(R.id.tvDetailDue);
        tvDetailNotes = findViewById(R.id.tvDetailNotes);
        tvItemsHeader = findViewById(R.id.tvItemsHeader);

        cardCollectDue = findViewById(R.id.cardCollectDue);
        etCollectAmount = findViewById(R.id.etCollectAmount);
        btnCollectDue = findViewById(R.id.btnCollectDue);

        rvOrderItems = findViewById(R.id.rvOrderItems);
        rvOrderItems.setLayoutManager(new LinearLayoutManager(this));
        adapter = new OrderItemsAdapter(itemList);
        rvOrderItems.setAdapter(adapter);

        btnCollectDue.setOnClickListener(v -> collectDueAmount());

        fetchOrderDetails();
    }

    private void fetchOrderDetails() {
        String url = Uri.parse(GET_ORDER_DETAILS_URL).buildUpon()
                .appendQueryParameter("order_id", String.valueOf(orderId))
                .build()
                .toString();

        StringRequest req = new StringRequest(
                Request.Method.GET,
                url,
                response -> {
                    String clean = cleanJson(response);
                    try {
                        JSONObject obj = new JSONObject(clean);
                        if (obj.optBoolean("error", true)) {
                            Toast.makeText(this, obj.optString("message", "Failed to load order details"), Toast.LENGTH_SHORT).show();
                            return;
                        }

                        JSONObject order = obj.optJSONObject("order");
                        if (order != null) {
                            bindOrderSummary(order);
                        }

                        itemList.clear();
                        JSONArray arr = obj.optJSONArray("items");
                        if (arr != null) {
                            for (int i = 0; i < arr.length(); i++) {
                                JSONObject m = arr.getJSONObject(i);
                                itemList.add(new OrderItemRow(
                                        m.optString("medicine_name", "Medicine"),
                                        m.optDouble("mrp", 0.0),
                                        m.optDouble("discount", 0.0),
                                        m.optDouble("quantity", 0.0),
                                        m.optDouble("net_price", 0.0),
                                        m.optDouble("total_price", 0.0)
                                ));
                            }
                        }

                        adapter.notifyDataSetChanged();
                        tvItemsHeader.setText(String.format(Locale.US, "Ordered Medicines (%d)", itemList.size()));

                    } catch (JSONException e) {
                        Log.e(TAG, "Details JSON error: " + response, e);
                        Toast.makeText(this, "Invalid server response", Toast.LENGTH_SHORT).show();
                    }
                },
                err -> Toast.makeText(this, "Network error loading order details", Toast.LENGTH_SHORT).show()
        );

        req.setRetryPolicy(new DefaultRetryPolicy(15000, 0, DefaultRetryPolicy.DEFAULT_BACKOFF_MULT));
        Volley.newRequestQueue(this).add(req);
    }

    private void bindOrderSummary(JSONObject order) {
        String businessName = order.optString("business_name", "Pharmacy");
        String officerName = order.optString("officer_name", "");
        String status = order.optString("status", "Active");
        String dateTime = order.optString("date_time", "");
        String location = order.optString("location", "");
        String landmark = order.optString("landmark", "");
        String notes = order.optString("notes", "");

        double subTotal = order.optDouble("sub_total", 0.0);
        double discount = order.optDouble("discount", 0.0);
        double grandTotal = order.optDouble("grand_total", 0.0);
        double paid = order.optDouble("paid", 0.0);
        currentDue = order.optDouble("due", 0.0);

        tvDetailBusinessName.setText(businessName);
        tvDetailOrderInfo.setText(String.format(Locale.US, "#ORD-%d • %s • %s", orderId, status, dateTime));

        if (tvDetailOfficerName != null) {
            if (isAdmin && !officerName.trim().isEmpty()) {
                tvDetailOfficerName.setVisibility(View.VISIBLE);
                tvDetailOfficerName.setText("Ordered by Officer: " + officerName.trim());
            } else {
                tvDetailOfficerName.setVisibility(View.GONE);
            }
        }

        String fullAddr = (location + " " + landmark).trim();
        if (!fullAddr.isEmpty()) {
            tvDetailAddress.setVisibility(View.VISIBLE);
            tvDetailAddress.setText(fullAddr);
        } else {
            tvDetailAddress.setVisibility(View.GONE);
        }

        tvDetailSubTotal.setText(String.format(Locale.US, "Subtotal: ৳ %.2f", subTotal));
        tvDetailDiscount.setText(String.format(Locale.US, "Order Discount: %.1f%%", discount));
        tvDetailGrandTotal.setText(String.format(Locale.US, "Grand Total: ৳ %.2f", grandTotal));
        tvDetailPaid.setText(String.format(Locale.US, "Paid: ৳ %.2f", paid));
        tvDetailDue.setText(String.format(Locale.US, "Due: ৳ %.2f", currentDue));

        if (!notes.isEmpty()) {
            tvDetailNotes.setVisibility(View.VISIBLE);
            tvDetailNotes.setText("Notes: " + notes);
        } else {
            tvDetailNotes.setVisibility(View.GONE);
        }

        if (cardCollectDue != null) {
            cardCollectDue.setVisibility(currentDue > 0.0 ? View.VISIBLE : View.GONE);
        }
    }

    private void collectDueAmount() {
        String raw = etCollectAmount.getText() != null ? etCollectAmount.getText().toString().trim() : "";
        if (raw.isEmpty()) {
            etCollectAmount.setError("Enter amount");
            etCollectAmount.requestFocus();
            return;
        }

        double amount;
        try {
            amount = Double.parseDouble(raw);
        } catch (NumberFormatException e) {
            etCollectAmount.setError("Invalid amount");
            etCollectAmount.requestFocus();
            return;
        }

        if (amount <= 0) {
            etCollectAmount.setError("Amount must be greater than 0");
            etCollectAmount.requestFocus();
            return;
        }

        if (amount > currentDue + 0.009) {
            etCollectAmount.setError(String.format(Locale.US, "Max due is ৳ %.2f", currentDue));
            etCollectAmount.requestFocus();
            return;
        }

        btnCollectDue.setEnabled(false);

        StringRequest req = new StringRequest(
                Request.Method.POST,
                COLLECT_DUE_URL,
                response -> {
                    btnCollectDue.setEnabled(true);
                    String clean = cleanJson(response);
                    try {
                        JSONObject obj = new JSONObject(clean);
                        Toast.makeText(this, obj.optString("message", "Updated"), Toast.LENGTH_SHORT).show();
                        if (!obj.optBoolean("error", true)) {
                            dataChanged = true;
                            setResult(RESULT_OK);
                            etCollectAmount.setText("");
                            fetchOrderDetails();
                        }
                    } catch (JSONException e) {
                        Log.e(TAG, "Collect due JSON error: " + response, e);
                        Toast.makeText(this, "Invalid server response", Toast.LENGTH_SHORT).show();
                    }
                },
                err -> {
                    btnCollectDue.setEnabled(true);
                    Toast.makeText(this, "Network error collecting due", Toast.LENGTH_SHORT).show();
                }
        ) {
            @Override
            protected Map<String, String> getParams() {
                Map<String, String> params = new HashMap<>();
                params.put("order_id", String.valueOf(orderId));
                params.put("amount", String.valueOf(amount));
                return params;
            }
        };

        req.setRetryPolicy(new DefaultRetryPolicy(15000, 0, DefaultRetryPolicy.DEFAULT_BACKOFF_MULT));
        Volley.newRequestQueue(this).add(req);
    }

    @Override
    public void onBackPressed() {
        if (dataChanged) {
            setResult(RESULT_OK);
        }
        super.onBackPressed();
    }

    private String cleanJson(String raw) {
        if (raw == null) return "";
        String trimmed = raw.trim();
        int idx = trimmed.indexOf("{");
        return idx > 0 ? trimmed.substring(idx) : trimmed;
    }

    private static class OrderItemsAdapter extends RecyclerView.Adapter<OrderItemsAdapter.ItemVH> {
        private final List<OrderItemRow> items;

        OrderItemsAdapter(List<OrderItemRow> items) {
            this.items = items;
        }

        @NonNull
        @Override
        public ItemVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_order_detail_medicine, parent, false);
            return new ItemVH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull ItemVH holder, int position) {
            OrderItemRow row = items.get(position);
            holder.tvDetailMedName.setText(row.medicineName);
            holder.tvDetailMedMeta.setText(String.format(
                    Locale.US,
                    "MRP: ৳%.2f | Disc: %.1f%% | Net: ৳%.2f | Qty: %.0f",
                    row.mrp, row.discount, row.netPrice, row.quantity
            ));
            holder.tvDetailMedTotal.setText(String.format(Locale.US, "Item Total: ৳ %.2f", row.totalPrice));
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        static class ItemVH extends RecyclerView.ViewHolder {
            final TextView tvDetailMedName, tvDetailMedMeta, tvDetailMedTotal;

            ItemVH(@NonNull View itemView) {
                super(itemView);
                tvDetailMedName = itemView.findViewById(R.id.tvDetailMedName);
                tvDetailMedMeta = itemView.findViewById(R.id.tvDetailMedMeta);
                tvDetailMedTotal = itemView.findViewById(R.id.tvDetailMedTotal);
            }
        }
    }
}