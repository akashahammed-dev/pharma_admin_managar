package com.vaknis.pharmaadminmanagar;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Spinner;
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
import com.google.android.material.textfield.TextInputEditText;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class OrderDueActivity extends AppCompatActivity {

    private static final String TAG = "ORDER_DUE";
    private static final String GET_CUSTOMERS_URL = "http://192.168.0.193:8888/api/pharma/get_customers.php";
    private static final String GET_MEDICINES_URL = "http://192.168.0.193:8888/api/pharma/get_medicines.php";
    private static final String ADD_ORDER_URL = "http://192.168.0.193:8888/api/pharma/add_order.php";

    private static class CustomerItem {
        final int id;
        final String name;
        final double discount;

        CustomerItem(int id, String name, double discount) {
            this.id = id;
            this.name = name;
            this.discount = discount;
        }

        @Override
        public String toString() {
            return name;
        }
    }

    private static class MedicineItem {
        final int id;
        final String name;
        final double mrp;
        final double defaultDiscount;

        MedicineItem(int id, String name, double mrp, double defaultDiscount) {
            this.id = id;
            this.name = name;
            this.mrp = mrp;
            this.defaultDiscount = defaultDiscount;
        }

        @Override
        public String toString() {
            return name + " (৳" + String.format(Locale.US, "%.2f", mrp) + ")";
        }
    }

    private static class CartItem {
        final int medicineId;
        final String medicineName;
        final double mrp;
        final double discount;
        final double quantity;
        final double netPrice;
        final double totalPrice;

        CartItem(int medicineId, String medicineName, double mrp, double discount, double quantity, double netPrice, double totalPrice) {
            this.medicineId = medicineId;
            this.medicineName = medicineName;
            this.mrp = mrp;
            this.discount = discount;
            this.quantity = quantity;
            this.netPrice = netPrice;
            this.totalPrice = totalPrice;
        }
    }

    private Spinner spCustomer, spMedicine;
    private TextView tvNetPricePreview, tvItemTotalPreview, tvSubTotalPreview, tvGrandTotalPreview, tvDuePreview;
    private TextInputEditText etItemMrp, etItemDiscount, etItemQty, etOrderDiscount, etPaid, etOrderNotes;
    private MaterialButton btnAddItem, btnSaveOrder;
    private RecyclerView rvCartItems;

    private final List<CustomerItem> customerList = new ArrayList<>();
    private final List<MedicineItem> medicineList = new ArrayList<>();
    private final List<CartItem> cartList = new ArrayList<>();
    private CartAdapter cartAdapter;

    private int currentUserId = -1;
    private String currentRole = "";
    private int selectedCustomerId = -1;
    private double customerDefaultDiscount = 0.0;
    private MedicineItem selectedMedicine = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_order_due);

        SharedPreferences prefs = getSharedPreferences(Login_Activity.PREF_NAME, Context.MODE_PRIVATE);
        currentUserId = prefs.getInt(Login_Activity.KEY_USER_ID, -1);
        currentRole = prefs.getString(Login_Activity.KEY_ROLE, "").trim().toLowerCase(Locale.ROOT);

        spCustomer = findViewById(R.id.spCustomer);
        spMedicine = findViewById(R.id.spMedicine);
        tvNetPricePreview = findViewById(R.id.tvNetPricePreview);
        tvItemTotalPreview = findViewById(R.id.tvItemTotalPreview);
        tvSubTotalPreview = findViewById(R.id.tvSubTotalPreview);
        tvGrandTotalPreview = findViewById(R.id.tvGrandTotalPreview);
        tvDuePreview = findViewById(R.id.tvDuePreview);

        etItemMrp = findViewById(R.id.etItemMrp);
        etItemDiscount = findViewById(R.id.etItemDiscount);
        etItemQty = findViewById(R.id.etItemQty);
        etOrderDiscount = findViewById(R.id.etOrderDiscount);
        etPaid = findViewById(R.id.etPaid);
        etOrderNotes = findViewById(R.id.etOrderNotes);

        btnAddItem = findViewById(R.id.btnAddItem);
        btnSaveOrder = findViewById(R.id.btnSaveOrder);
        rvCartItems = findViewById(R.id.rvCartItems);

        rvCartItems.setLayoutManager(new LinearLayoutManager(this));
        cartAdapter = new CartAdapter(cartList, position -> {
            cartList.remove(position);
            cartAdapter.notifyDataSetChanged();
            recalculateOrderSummary();
        });
        rvCartItems.setAdapter(cartAdapter);

        setupItemCalculationListeners();
        setupOrderSummaryListeners();

        btnAddItem.setOnClickListener(v -> addMedicineToCart());
        btnSaveOrder.setOnClickListener(v -> saveOrderWithItems());

        loadCustomers();
        loadMedicines();
    }

    private void loadCustomers() {
        String url = Uri.parse(GET_CUSTOMERS_URL).buildUpon()
                .appendQueryParameter("user_id", String.valueOf(currentUserId))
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
                            Toast.makeText(this, obj.optString("message", "Failed to load customers"), Toast.LENGTH_SHORT).show();
                            return;
                        }
                        customerList.clear();
                        JSONArray arr = obj.optJSONArray("customers");
                        if (arr != null) {
                            for (int i = 0; i < arr.length(); i++) {
                                JSONObject c = arr.getJSONObject(i);
                                customerList.add(new CustomerItem(
                                        c.optInt("id", -1),
                                        c.optString("business_name", ""),
                                        c.optDouble("discount", 0.0)
                                ));
                            }
                        }

                        ArrayAdapter<CustomerItem> adapter = new ArrayAdapter<>(
                                this,
                                android.R.layout.simple_spinner_item,
                                customerList
                        );
                        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
                        spCustomer.setAdapter(adapter);

                        spCustomer.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                            @Override
                            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                                if (position >= 0 && position < customerList.size()) {
                                    CustomerItem item = customerList.get(position);
                                    selectedCustomerId = item.id;
                                    customerDefaultDiscount = item.discount;
                                    etItemDiscount.setText(String.valueOf(customerDefaultDiscount));
                                    etOrderDiscount.setText(String.valueOf(customerDefaultDiscount));
                                    recalculateItemPreview();
                                    recalculateOrderSummary();
                                }
                            }

                            @Override
                            public void onNothingSelected(AdapterView<?> parent) {
                                selectedCustomerId = -1;
                            }
                        });

                    } catch (JSONException e) {
                        Log.e(TAG, "Customer JSON error: " + response, e);
                    }
                },
                err -> Toast.makeText(this, "Network error loading customers", Toast.LENGTH_SHORT).show()
        );

        req.setRetryPolicy(new DefaultRetryPolicy(15000, 0, DefaultRetryPolicy.DEFAULT_BACKOFF_MULT));
        Volley.newRequestQueue(this).add(req);
    }

    private void loadMedicines() {
        StringRequest req = new StringRequest(
                Request.Method.GET,
                GET_MEDICINES_URL,
                response -> {
                    String clean = cleanJson(response);
                    try {
                        JSONObject obj = new JSONObject(clean);
                        if (obj.optBoolean("error", true)) {
                            Toast.makeText(this, obj.optString("message", "Failed to load medicines"), Toast.LENGTH_SHORT).show();
                            return;
                        }
                        medicineList.clear();
                        JSONArray arr = obj.optJSONArray("medicines");
                        if (arr != null) {
                            for (int i = 0; i < arr.length(); i++) {
                                JSONObject m = arr.getJSONObject(i);
                                double medDisc = m.optDouble("default_discount", 0.0);
                                medicineList.add(new MedicineItem(
                                        m.optInt("id", -1),
                                        m.optString("name", ""),
                                        m.optDouble("mrp", 0.0),
                                        medDisc
                                ));
                            }
                        }

                        ArrayAdapter<MedicineItem> adapter = new ArrayAdapter<>(
                                this,
                                android.R.layout.simple_spinner_item,
                                medicineList
                        );
                        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
                        spMedicine.setAdapter(adapter);

                        spMedicine.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                            @Override
                            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                                if (position >= 0 && position < medicineList.size()) {
                                    selectedMedicine = medicineList.get(position);
                                    etItemMrp.setText(String.format(Locale.US, "%.2f", selectedMedicine.mrp));
                                    double effectiveDisc = customerDefaultDiscount > 0 ? customerDefaultDiscount : selectedMedicine.defaultDiscount;
                                    etItemDiscount.setText(String.valueOf(effectiveDisc));
                                    recalculateItemPreview();
                                }
                            }

                            @Override
                            public void onNothingSelected(AdapterView<?> parent) {
                                selectedMedicine = null;
                            }
                        });

                    } catch (JSONException e) {
                        Log.e(TAG, "Medicine JSON error: " + response, e);
                    }
                },
                err -> Toast.makeText(this, "Network error loading medicines", Toast.LENGTH_SHORT).show()
        );

        req.setRetryPolicy(new DefaultRetryPolicy(15000, 0, DefaultRetryPolicy.DEFAULT_BACKOFF_MULT));
        Volley.newRequestQueue(this).add(req);
    }

    private void setupItemCalculationListeners() {
        TextWatcher watcher = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                recalculateItemPreview();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        };

        etItemMrp.addTextChangedListener(watcher);
        etItemDiscount.addTextChangedListener(watcher);
        etItemQty.addTextChangedListener(watcher);
    }

    private void setupOrderSummaryListeners() {
        TextWatcher watcher = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                recalculateOrderSummary();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        };

        etOrderDiscount.addTextChangedListener(watcher);
        etPaid.addTextChangedListener(watcher);
    }

    private void recalculateItemPreview() {
        double mrp = parseDoubleSafe(etItemMrp);
        double disc = parseDoubleSafe(etItemDiscount);
        double qty = parseDoubleSafe(etItemQty);

        double netPrice = mrp - ((mrp * disc) / 100.0);
        if (netPrice < 0) netPrice = 0.0;

        double itemTotal = netPrice * qty;
        if (itemTotal < 0) itemTotal = 0.0;

        if (tvNetPricePreview != null) {
            tvNetPricePreview.setText(String.format(Locale.US, "Net Price: ৳ %.2f", netPrice));
        }
        if (tvItemTotalPreview != null) {
            tvItemTotalPreview.setText(String.format(Locale.US, "Item Total: ৳ %.2f", itemTotal));
        }
    }

    private void addMedicineToCart() {
        if (selectedMedicine == null) {
            Toast.makeText(this, "Please select a medicine", Toast.LENGTH_SHORT).show();
            return;
        }

        double mrp = parseDoubleSafe(etItemMrp);
        double disc = parseDoubleSafe(etItemDiscount);
        double qty = parseDoubleSafe(etItemQty);

        if (mrp <= 0) {
            etItemMrp.setError("MRP must be greater than 0");
            etItemMrp.requestFocus();
            return;
        }

        if (qty <= 0) {
            etItemQty.setError("Quantity must be greater than 0");
            etItemQty.requestFocus();
            return;
        }

        double netPrice = mrp - ((mrp * disc) / 100.0);
        if (netPrice < 0) netPrice = 0.0;
        double totalPrice = Math.round(netPrice * qty * 100.0) / 100.0;
        netPrice = Math.round(netPrice * 100.0) / 100.0;

        cartList.add(new CartItem(
                selectedMedicine.id,
                selectedMedicine.name,
                mrp,
                disc,
                qty,
                netPrice,
                totalPrice
        ));

        cartAdapter.notifyDataSetChanged();
        etItemQty.setText("");
        recalculateItemPreview();
        recalculateOrderSummary();
    }

    private double calculateSubTotal() {
        double sum = 0.0;
        for (CartItem item : cartList) {
            sum += item.totalPrice;
        }
        return Math.round(sum * 100.0) / 100.0;
    }

    private void recalculateOrderSummary() {
        double subTotal = calculateSubTotal();
        double orderDisc = parseDoubleSafe(etOrderDiscount);
        double paid = parseDoubleSafe(etPaid);

        double grandTotal = subTotal - ((subTotal * orderDisc) / 100.0);
        if (grandTotal < 0) grandTotal = 0.0;
        grandTotal = Math.round(grandTotal * 100.0) / 100.0;

        double due = grandTotal - paid;
        if (due < 0) due = 0.0;
        due = Math.round(due * 100.0) / 100.0;

        if (tvSubTotalPreview != null) {
            tvSubTotalPreview.setText(String.format(Locale.US, "Subtotal: ৳ %.2f", subTotal));
        }
        if (tvGrandTotalPreview != null) {
            tvGrandTotalPreview.setText(String.format(Locale.US, "Grand Total: ৳ %.2f", grandTotal));
        }
        if (tvDuePreview != null) {
            tvDuePreview.setText(String.format(Locale.US, "Due Amount: ৳ %.2f", due));
        }
    }

    private void saveOrderWithItems() {
        if (selectedCustomerId <= 0) {
            Toast.makeText(this, "Please select a customer", Toast.LENGTH_SHORT).show();
            return;
        }

        if (cartList.isEmpty()) {
            Toast.makeText(this, "Please add at least one medicine to the order", Toast.LENGTH_SHORT).show();
            return;
        }

        double subTotal = calculateSubTotal();
        double orderDisc = parseDoubleSafe(etOrderDiscount);
        double paid = parseDoubleSafe(etPaid);
        String notes = etOrderNotes.getText() != null ? etOrderNotes.getText().toString().trim() : "";

        JSONArray itemsArray = new JSONArray();
        try {
            for (CartItem c : cartList) {
                JSONObject obj = new JSONObject();
                obj.put("medicine_id", c.medicineId);
                obj.put("medicine_name", c.medicineName);
                obj.put("mrp", c.mrp);
                obj.put("discount", c.discount);
                obj.put("quantity", c.quantity);
                obj.put("net_price", c.netPrice);
                obj.put("total_price", c.totalPrice);
                itemsArray.put(obj);
            }
        } catch (JSONException e) {
            Toast.makeText(this, "Failed to prepare order items", Toast.LENGTH_SHORT).show();
            return;
        }

        final String itemsJsonString = itemsArray.toString();
        btnSaveOrder.setEnabled(false);

        StringRequest req = new StringRequest(
                Request.Method.POST,
                ADD_ORDER_URL,
                response -> {
                    btnSaveOrder.setEnabled(true);
                    String clean = cleanJson(response);
                    try {
                        JSONObject obj = new JSONObject(clean);
                        Toast.makeText(this, obj.optString("message", "Done"), Toast.LENGTH_SHORT).show();
                        if (!obj.optBoolean("error", true)) {
                            setResult(RESULT_OK);
                            finish();
                        }
                    } catch (JSONException e) {
                        Log.e(TAG, "Save order JSON error: " + response, e);
                        Toast.makeText(this, "Invalid server response", Toast.LENGTH_SHORT).show();
                    }
                },
                err -> {
                    btnSaveOrder.setEnabled(true);
                    Toast.makeText(this, "Network error saving order", Toast.LENGTH_SHORT).show();
                }
        ) {
            @Override
            protected Map<String, String> getParams() {
                Map<String, String> params = new HashMap<>();
                params.put("officer_id", String.valueOf(currentUserId));
                params.put("customer_id", String.valueOf(selectedCustomerId));
                params.put("sub_total", String.valueOf(subTotal));
                params.put("discount", String.valueOf(orderDisc));
                params.put("paid", String.valueOf(paid));
                params.put("notes", notes);
                params.put("items", itemsJsonString);
                return params;
            }
        };

        req.setRetryPolicy(new DefaultRetryPolicy(15000, 0, DefaultRetryPolicy.DEFAULT_BACKOFF_MULT));
        Volley.newRequestQueue(this).add(req);
    }

    private double parseDoubleSafe(TextInputEditText et) {
        if (et == null || et.getText() == null) return 0.0;
        String s = et.getText().toString().trim();
        if (s.isEmpty() || ".".equals(s)) return 0.0;
        try {
            return Double.parseDouble(s);
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }

    private String cleanJson(String raw) {
        if (raw == null) return "";
        String trimmed = raw.trim();
        int idx = trimmed.indexOf("{");
        return idx > 0 ? trimmed.substring(idx) : trimmed;
    }

    private interface OnItemRemoveListener {
        void onRemove(int position);
    }

    private static class CartAdapter extends RecyclerView.Adapter<CartAdapter.CartVH> {
        private final List<CartItem> items;
        private final OnItemRemoveListener removeListener;

        CartAdapter(List<CartItem> items, OnItemRemoveListener removeListener) {
            this.items = items;
            this.removeListener = removeListener;
        }

        @NonNull
        @Override
        public CartVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_order_cart, parent, false);
            return new CartVH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull CartVH holder, int position) {
            CartItem item = items.get(position);
            holder.tvCartMedName.setText(item.medicineName);
            holder.tvCartDetails.setText(String.format(
                    Locale.US,
                    "MRP: ৳%.2f | Disc: %.1f%% | Net: ৳%.2f | Qty: %.0f",
                    item.mrp, item.discount, item.netPrice, item.quantity
            ));
            holder.tvCartLineTotal.setText(String.format(Locale.US, "Total: ৳ %.2f", item.totalPrice));
            holder.tvCartRemove.setOnClickListener(v -> {
                int pos = holder.getAdapterPosition();
                if (pos != RecyclerView.NO_POSITION && removeListener != null) {
                    removeListener.onRemove(pos);
                }
            });
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        static class CartVH extends RecyclerView.ViewHolder {
            final TextView tvCartMedName, tvCartDetails, tvCartLineTotal, tvCartRemove;

            CartVH(@NonNull View itemView) {
                super(itemView);
                tvCartMedName = itemView.findViewById(R.id.tvCartMedName);
                tvCartDetails = itemView.findViewById(R.id.tvCartDetails);
                tvCartLineTotal = itemView.findViewById(R.id.tvCartLineTotal);
                tvCartRemove = itemView.findViewById(R.id.tvCartRemove);
            }
        }
    }
}