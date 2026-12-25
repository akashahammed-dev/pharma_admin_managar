package com.vaknis.pharmaadminmanagar;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.android.volley.DefaultRetryPolicy;
import com.android.volley.Request;
import com.android.volley.toolbox.JsonObjectRequest;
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
    private static final String RECEIVE_ORDER_CASH_URL = "http://192.168.0.193:8888/api/pharma/receive_order_cash.php";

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

    // Admin-only Cash Handover / Settlement views
    private MaterialCardView cardAdminSettlement;
    private TextView tvSettlementStatus, tvSettlementSummary, tvHandoverHistory;
    private MaterialButton btnConfirmCashReceived;

    private final List<OrderItemRow> itemList = new ArrayList<>();
    private OrderItemsAdapter adapter;

    private int currentUserId = -1;
    private String currentRole = "";
    private int orderId = -1;
    private double currentDue = 0.0;
    private double currentPaid = 0.0;
    private double currentReceived = 0.0;
    private double currentPendingHandover = 0.0;
    private boolean dataChanged = false;
    private boolean isAdmin = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_order_details);

        SharedPreferences prefs = getSharedPreferences(Login_Activity.PREF_NAME, Context.MODE_PRIVATE);
        currentUserId = prefs.getInt(Login_Activity.KEY_USER_ID, -1);
        currentRole = prefs.getString(Login_Activity.KEY_ROLE, "").trim().toLowerCase(Locale.ROOT);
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

        if (isAdmin) {
            attachAdminSettlementCard();
        }

        btnCollectDue.setOnClickListener(v -> collectDueAmount());

        fetchOrderDetails();
    }

    private void attachAdminSettlementCard() {
        if (cardCollectDue == null || !(cardCollectDue.getParent() instanceof ViewGroup)) return;
        ViewGroup parent = (ViewGroup) cardCollectDue.getParent();
        float density = getResources().getDisplayMetrics().density;

        cardAdminSettlement = new MaterialCardView(this);
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        cardLp.topMargin = (int) (12 * density);
        cardLp.bottomMargin = (int) (12 * density);
        cardAdminSettlement.setLayoutParams(cardLp);
        cardAdminSettlement.setCardElevation(3f * density);
        cardAdminSettlement.setRadius(10f * density);
        cardAdminSettlement.setCardBackgroundColor(Color.parseColor("#F8FAFC"));

        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (14 * density);
        inner.setPadding(pad, pad, pad, pad);

        TextView tvTitle = new TextView(this);
        tvTitle.setText("Admin Cash Handover (Internal)");
        tvTitle.setTextSize(15f);
        tvTitle.setTextColor(Color.parseColor("#1E293B"));
        inner.addView(tvTitle);

        tvSettlementStatus = new TextView(this);
        tvSettlementStatus.setText("Status: PENDING");
        tvSettlementStatus.setTextSize(12f);
        tvSettlementStatus.setTextColor(Color.parseColor("#B45309"));
        tvSettlementStatus.setPadding(0, (int) (4 * density), 0, (int) (4 * density));
        inner.addView(tvSettlementStatus);

        tvSettlementSummary = new TextView(this);
        tvSettlementSummary.setText("Collected: ৳ 0.00 | Received: ৳ 0.00 | Pending: ৳ 0.00");
        tvSettlementSummary.setTextSize(13f);
        tvSettlementSummary.setTextColor(Color.parseColor("#0F172A"));
        inner.addView(tvSettlementSummary);

        btnConfirmCashReceived = new MaterialButton(this);
        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        btnLp.topMargin = (int) (10 * density);
        btnConfirmCashReceived.setLayoutParams(btnLp);
        btnConfirmCashReceived.setText("Confirm Cash Received");
        btnConfirmCashReceived.setAllCaps(false);
        btnConfirmCashReceived.setBackgroundColor(Color.parseColor("#00695C"));
        btnConfirmCashReceived.setTextColor(Color.WHITE);
        btnConfirmCashReceived.setOnClickListener(v -> showReceiveCashDialog());
        inner.addView(btnConfirmCashReceived);

        tvHandoverHistory = new TextView(this);
        tvHandoverHistory.setTextSize(12f);
        tvHandoverHistory.setTextColor(Color.parseColor("#475569"));
        tvHandoverHistory.setPadding(0, (int) (10 * density), 0, 0);
        tvHandoverHistory.setVisibility(View.GONE);
        inner.addView(tvHandoverHistory);

        cardAdminSettlement.addView(inner);

        int idx = parent.indexOfChild(cardCollectDue);
        parent.addView(cardAdminSettlement, idx >= 0 ? idx + 1 : parent.getChildCount());
    }

    private void showReceiveCashDialog() {
        if (currentPendingHandover <= 0.009) {
            Toast.makeText(this, "All collected cash for this order is already settled", Toast.LENGTH_SHORT).show();
            return;
        }

        float density = getResources().getDisplayMetrics().density;
        int pad = (int) (16 * density);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, pad, pad, pad / 2);

        TextView tvInfo = new TextView(this);
        tvInfo.setText(String.format(Locale.US, "Pending from officer: ৳ %.2f", currentPendingHandover));
        tvInfo.setTextColor(Color.parseColor("#334155"));
        box.addView(tvInfo);

        EditText etAmount = new EditText(this);
        etAmount.setHint("Amount received from officer");
        etAmount.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etAmount.setText(String.format(Locale.US, "%.2f", currentPendingHandover));
        box.addView(etAmount);

        EditText etNote = new EditText(this);
        etNote.setHint("Note (optional, e.g. 4000 cash, 1000 tomorrow)");
        etNote.setInputType(InputType.TYPE_CLASS_TEXT);
        box.addView(etNote);

        new AlertDialog.Builder(this)
                .setTitle("Confirm Cash Handover")
                .setView(box)
                .setPositiveButton("Confirm", (d, w) -> {
                    String amtRaw = etAmount.getText().toString().trim();
                    String noteRaw = etNote.getText().toString().trim();
                    double amt;
                    try {
                        amt = Double.parseDouble(amtRaw);
                    } catch (Exception e) {
                        Toast.makeText(this, "Enter valid amount", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (amt <= 0 || amt > currentPendingHandover + 0.01) {
                        Toast.makeText(this, "Amount must be between 0 and pending handover", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    submitCashHandover(amt, noteRaw);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void submitCashHandover(double amount, String note) {
        JSONObject payload = new JSONObject();
        try {
            payload.put("role", currentRole);
            payload.put("order_id", orderId);
            payload.put("amount", amount);
            payload.put("received_by", currentUserId);
            payload.put("note", note);
        } catch (JSONException e) {
            Toast.makeText(this, "Request error", Toast.LENGTH_SHORT).show();
            return;
        }

        if (btnConfirmCashReceived != null) btnConfirmCashReceived.setEnabled(false);

        JsonObjectRequest req = new JsonObjectRequest(
                Request.Method.POST,
                RECEIVE_ORDER_CASH_URL,
                payload,
                response -> {
                    if (btnConfirmCashReceived != null) btnConfirmCashReceived.setEnabled(true);
                    Toast.makeText(this, response.optString("message", "Updated"), Toast.LENGTH_SHORT).show();
                    if (!response.optBoolean("error", true)) {
                        dataChanged = true;
                        setResult(RESULT_OK);
                        fetchOrderDetails();
                    }
                },
                err -> {
                    if (btnConfirmCashReceived != null) btnConfirmCashReceived.setEnabled(true);
                    Toast.makeText(this, "Network error recording cash handover", Toast.LENGTH_SHORT).show();
                }
        );

        req.setRetryPolicy(new DefaultRetryPolicy(15000, 0, DefaultRetryPolicy.DEFAULT_BACKOFF_MULT));
        Volley.newRequestQueue(this).add(req);
    }

    private void fetchOrderDetails() {
        String url = Uri.parse(GET_ORDER_DETAILS_URL).buildUpon()
                .appendQueryParameter("order_id", String.valueOf(orderId))
                .appendQueryParameter("role", currentRole)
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
                                String medName = cleanJsonString(m, "medicine_name", "Medicine");
                                double mrp = m.optDouble("mrp", 0.0);
                                double discount = m.optDouble("discount", 0.0);
                                double quantity = m.optDouble("quantity", 0.0);
                                double netPrice = m.optDouble("net_price", 0.0);
                                double totalPrice = m.optDouble("total_price", 0.0);
                                if (totalPrice <= 0.0001 && netPrice > 0.0 && quantity > 0.0) {
                                    totalPrice = netPrice * quantity;
                                }
                                itemList.add(new OrderItemRow(
                                        medName,
                                        mrp,
                                        discount,
                                        quantity,
                                        netPrice,
                                        totalPrice
                                ));
                            }
                        }

                        adapter.notifyDataSetChanged();
                        tvItemsHeader.setText(String.format(Locale.US, "Ordered Medicines (%d)", itemList.size()));

                        if (isAdmin) {
                            bindHandoverHistory(obj.optJSONArray("handovers"));
                        }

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
        String businessName = cleanJsonString(order, "business_name", "Pharmacy");
        String officerName = cleanJsonString(order, "officer_name", "");
        String status = cleanJsonString(order, "status", "Active");
        String dateTime = cleanJsonString(order, "date_time", "");
        String location = cleanJsonString(order, "location", "");
        String landmark = cleanJsonString(order, "landmark", "");
        String notes = cleanJsonString(order, "notes", "");

        double subTotal = order.optDouble("sub_total", 0.0);
        double discount = order.optDouble("discount", 0.0);
        double grandTotal = order.optDouble("grand_total", 0.0);
        currentPaid = order.optDouble("paid", 0.0);
        currentDue = order.optDouble("due", 0.0);

        tvDetailBusinessName.setText(businessName);
        tvDetailOrderInfo.setText(String.format(Locale.US, "#ORD-%d • %s • %s", orderId, status, dateTime));

        if (tvDetailOfficerName != null) {
            if (isAdmin && !officerName.isEmpty()) {
                tvDetailOfficerName.setVisibility(View.VISIBLE);
                tvDetailOfficerName.setText("Ordered by Officer: " + officerName);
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
        tvDetailPaid.setText(String.format(Locale.US, "Paid: ৳ %.2f", currentPaid));
        tvDetailDue.setText(String.format(Locale.US, "Due: ৳ %.2f", currentDue));

        if (tvDetailNotes != null) {
            if (!notes.isEmpty()) {
                tvDetailNotes.setVisibility(View.VISIBLE);
                tvDetailNotes.setText("Notes: " + notes);
            } else {
                tvDetailNotes.setVisibility(View.GONE);
            }
        }

        if (cardCollectDue != null) {
            cardCollectDue.setVisibility(currentDue > 0.0 ? View.VISIBLE : View.GONE);
        }

        if (isAdmin && cardAdminSettlement != null) {
            currentReceived = order.optDouble("received_amount", 0.0);
            currentPendingHandover = Math.max(0.0, currentPaid - currentReceived);
            String settleStatus = cleanJsonString(order, "settlement_status", "pending").toUpperCase(Locale.ROOT);

            cardAdminSettlement.setVisibility(View.VISIBLE);
            tvSettlementStatus.setText("Settlement Status: " + settleStatus);
            if ("SETTLED".equals(settleStatus)) {
                tvSettlementStatus.setTextColor(Color.parseColor("#00695C"));
            } else if ("PARTIAL".equals(settleStatus)) {
                tvSettlementStatus.setTextColor(Color.parseColor("#B45309"));
            } else {
                tvSettlementStatus.setTextColor(Color.parseColor("#C62828"));
            }

            tvSettlementSummary.setText(String.format(
                    Locale.US,
                    "Collected: ৳ %.2f | Received: ৳ %.2f | Pending: ৳ %.2f",
                    currentPaid, currentReceived, currentPendingHandover
            ));

            if (btnConfirmCashReceived != null) {
                btnConfirmCashReceived.setVisibility(currentPendingHandover > 0.009 ? View.VISIBLE : View.GONE);
            }
        }
    }

    private void bindHandoverHistory(JSONArray arr) {
        if (tvHandoverHistory == null) return;
        if (arr == null || arr.length() == 0) {
            tvHandoverHistory.setVisibility(View.GONE);
            return;
        }
        StringBuilder sb = new StringBuilder("Handover History:\n");
        for (int i = 0; i < arr.length(); i++) {
            JSONObject h = arr.optJSONObject(i);
            if (h == null) continue;
            double amt = h.optDouble("amount", 0.0);
            String dt = cleanJsonString(h, "created_at", "");
            String by = cleanJsonString(h, "received_by_name", "Admin");
            String note = cleanJsonString(h, "note", "");
            sb.append(String.format(Locale.US, "• ৳ %.2f on %s (by %s)", amt, dt, by));
            if (!note.isEmpty()) sb.append(" — ").append(note);
            if (i < arr.length() - 1) sb.append("\n");
        }
        tvHandoverHistory.setText(sb.toString());
        tvHandoverHistory.setVisibility(View.VISIBLE);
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

    private String cleanJsonString(JSONObject obj, String key, String fallback) {
        if (obj == null || obj.isNull(key)) return fallback;
        String val = obj.optString(key, "").trim();
        if (val.isEmpty() || "null".equalsIgnoreCase(val)) return fallback;
        return val;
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