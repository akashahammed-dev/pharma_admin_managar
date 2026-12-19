package com.vaknis.pharmaadminmanagar;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.text.InputType;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.cardview.widget.CardView;

import com.android.volley.DefaultRetryPolicy;
import com.android.volley.Request;
import com.android.volley.toolbox.StringRequest;
import com.android.volley.toolbox.Volley;
import com.google.android.material.button.MaterialButton;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class InventoryActivity extends AppCompatActivity {

    private static final String TAG = "INVENTORY_SCREEN";
    private static final String GET_MEDICINES_URL = "http://192.168.0.193:8888/api/pharma/get_medicines.php";
    private static final String RESTOCK_URL = "http://192.168.0.193:8888/api/pharma/restock_medicine.php";

    private LinearLayout listContainer;
    private TextView tvHeaderSub;
    private String currentRole = "";
    private boolean isAdmin = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        SharedPreferences prefs = getSharedPreferences(Login_Activity.PREF_NAME, Context.MODE_PRIVATE);
        currentRole = prefs.getString(Login_Activity.KEY_ROLE, "").trim().toLowerCase(Locale.ROOT);
        isAdmin = "admin".equals(currentRole);

        int pad = (int) (14 * getResources().getDisplayMetrics().density);

        ScrollView scrollView = new ScrollView(this);
        scrollView.setBackgroundColor(Color.parseColor("#F3F4F9"));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad * 2);
        scrollView.addView(root);

        TextView tvTitle = new TextView(this);
        tvTitle.setText(isAdmin ? "Inventory & Stock Management" : "Medicine Stock View");
        tvTitle.setTextSize(20f);
        tvTitle.setTextColor(Color.parseColor("#1A1A1A"));
        root.addView(tvTitle);

        tvHeaderSub = new TextView(this);
        tvHeaderSub.setText("Loading medicines...");
        tvHeaderSub.setTextSize(13f);
        tvHeaderSub.setTextColor(Color.parseColor("#555555"));
        tvHeaderSub.setPadding(0, 4, 0, pad);
        root.addView(tvHeaderSub);

        listContainer = new LinearLayout(this);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        root.addView(listContainer);

        setContentView(scrollView);
        fetchMedicines();
    }

    private void fetchMedicines() {
        StringRequest req = new StringRequest(
                Request.Method.GET,
                GET_MEDICINES_URL,
                response -> {
                    String clean = cleanJson(response);
                    try {
                        JSONObject obj = new JSONObject(clean);
                        if (obj.optBoolean("error", true)) {
                            Toast.makeText(this, obj.optString("message", "Failed to load"), Toast.LENGTH_SHORT).show();
                            return;
                        }
                        JSONArray arr = obj.optJSONArray("medicines");
                        renderMedicines(arr != null ? arr : new JSONArray());
                    } catch (Exception e) {
                        Log.e(TAG, "Parse error: " + response, e);
                        Toast.makeText(this, "Invalid server response", Toast.LENGTH_SHORT).show();
                    }
                },
                err -> Toast.makeText(this, "Network error loading inventory", Toast.LENGTH_SHORT).show()
        );
        req.setRetryPolicy(new DefaultRetryPolicy(15000, 0, DefaultRetryPolicy.DEFAULT_BACKOFF_MULT));
        Volley.newRequestQueue(this).add(req);
    }

    private void renderMedicines(JSONArray arr) {
        listContainer.removeAllViews();
        tvHeaderSub.setText(String.format(Locale.US, "Total medicines: %d", arr.length()));

        int pad = (int) (14 * getResources().getDisplayMetrics().density);
        for (int i = 0; i < arr.length(); i++) {
            JSONObject m = arr.optJSONObject(i);
            if (m == null) continue;

            int id = m.optInt("id", 0);
            String name = m.optString("name", "Medicine");
            String packSize = m.optString("pack_size", "");
            double mrp = m.optDouble("mrp", 0.0);
            int stockQty = m.optInt("stock_qty", 0);
            int lowAlert = m.optInt("low_stock_alert", 10);

            CardView card = new CardView(this);
            LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cardLp.bottomMargin = (int) (10 * getResources().getDisplayMetrics().density);
            card.setLayoutParams(cardLp);
            card.setRadius(24f);
            card.setCardElevation(3f);
            card.setCardBackgroundColor(Color.WHITE);

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(pad, pad, pad, pad);
            card.addView(row);

            LinearLayout info = new LinearLayout(this);
            info.setOrientation(LinearLayout.VERTICAL);
            info.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView tvName = new TextView(this);
            tvName.setText(packSize.isEmpty() ? name : name + " (" + packSize + ")");
            tvName.setTextSize(15f);
            tvName.setTextColor(Color.parseColor("#1A1A1A"));
            info.addView(tvName);

            TextView tvStock = new TextView(this);
            tvStock.setText(String.format(Locale.US, "MRP: ৳ %.2f  •  Stock: %d pcs", mrp, stockQty));
            tvStock.setTextSize(13f);
            if (stockQty <= 0) {
                tvStock.setTextColor(Color.parseColor("#C62828"));
            } else if (stockQty <= lowAlert) {
                tvStock.setTextColor(Color.parseColor("#EF6C00"));
            } else {
                tvStock.setTextColor(Color.parseColor("#00695C"));
            }
            info.addView(tvStock);
            row.addView(info);

            if (isAdmin) {
                MaterialButton btnAddStock = new MaterialButton(this);
                btnAddStock.setText("+ Stock");
                btnAddStock.setAllCaps(false);
                btnAddStock.setBackgroundColor(Color.parseColor("#4A148C"));
                btnAddStock.setTextColor(Color.WHITE);
                btnAddStock.setOnClickListener(v -> showRestockDialog(id, name));
                row.addView(btnAddStock);
            }

            listContainer.addView(card);
        }
    }

    private void showRestockDialog(int medicineId, String medicineName) {
        EditText etQty = new EditText(this);
        etQty.setInputType(InputType.TYPE_CLASS_NUMBER);
        etQty.setHint("Add quantity (pcs)");

        new AlertDialog.Builder(this)
                .setTitle("Restock: " + medicineName)
                .setView(etQty)
                .setPositiveButton("Add", (d, w) -> {
                    String raw = etQty.getText().toString().trim();
                    int addQty = 0;
                    try {
                        addQty = Integer.parseInt(raw);
                    } catch (NumberFormatException ignored) {
                    }
                    if (addQty <= 0) {
                        Toast.makeText(this, "Enter valid quantity", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    sendRestock(medicineId, addQty);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void sendRestock(int medicineId, int addQty) {
        StringRequest req = new StringRequest(
                Request.Method.POST,
                RESTOCK_URL,
                response -> {
                    String clean = cleanJson(response);
                    try {
                        JSONObject obj = new JSONObject(clean);
                        Toast.makeText(this, obj.optString("message", "Updated"), Toast.LENGTH_SHORT).show();
                        if (!obj.optBoolean("error", true)) {
                            fetchMedicines();
                        }
                    } catch (Exception e) {
                        Toast.makeText(this, "Invalid response", Toast.LENGTH_SHORT).show();
                    }
                },
                err -> Toast.makeText(this, "Network error updating stock", Toast.LENGTH_SHORT).show()
        ) {
            @Override
            protected Map<String, String> getParams() {
                Map<String, String> params = new HashMap<>();
                params.put("role", currentRole);
                params.put("medicine_id", String.valueOf(medicineId));
                params.put("add_qty", String.valueOf(addQty));
                return params;
            }
        };
        req.setRetryPolicy(new DefaultRetryPolicy(15000, 0, DefaultRetryPolicy.DEFAULT_BACKOFF_MULT));
        Volley.newRequestQueue(this).add(req);
    }

    private String cleanJson(String raw) {
        if (raw == null) return "";
        String t = raw.trim();
        int idx = t.indexOf("{");
        return idx > 0 ? t.substring(idx) : t;
    }
}