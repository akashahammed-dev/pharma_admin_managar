package com.vaknis.pharmaadminmanagar;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.util.Log;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.android.volley.DefaultRetryPolicy;
import com.android.volley.Request;
import com.android.volley.toolbox.StringRequest;
import com.android.volley.toolbox.Volley;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class AddMedicineActivity extends AppCompatActivity {

    private static final String TAG = "ADD_MEDICINE";
    private static final String ADD_MEDICINE_URL = "http://192.168.0.193:8888/api/pharma/add_medicine.php";

    private TextInputEditText etMedName, etGenericName, etCompanyName, etPackSize, etMedMrp, etMedDiscount, etMedStock;
    private MaterialButton btnSaveMedicine;

    private String currentRole = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_add_medicine);

        SharedPreferences prefs = getSharedPreferences(Login_Activity.PREF_NAME, Context.MODE_PRIVATE);
        currentRole = prefs.getString(Login_Activity.KEY_ROLE, "").trim().toLowerCase(Locale.ROOT);

        if (!"admin".equals(currentRole)) {
            Toast.makeText(this, "Only admin can manage inventory", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        etMedName = findViewById(R.id.etMedName);
        etGenericName = findViewById(R.id.etGenericName);
        etCompanyName = findViewById(R.id.etCompanyName);
        etPackSize = findViewById(R.id.etPackSize);
        etMedMrp = findViewById(R.id.etMedMrp);
        etMedDiscount = findViewById(R.id.etMedDiscount);
        etMedStock = findViewById(R.id.etMedStock);
        btnSaveMedicine = findViewById(R.id.btnSaveMedicine);

        btnSaveMedicine.setOnClickListener(v -> saveMedicine());
    }

    private void saveMedicine() {
        String name = textOf(etMedName);
        String generic = textOf(etGenericName);
        String company = textOf(etCompanyName);
        String packSize = textOf(etPackSize);
        String mrpStr = textOf(etMedMrp);
        String discStr = textOf(etMedDiscount);
        String stockStr = textOf(etMedStock);

        if (name.isEmpty()) {
            etMedName.setError("Medicine name is required");
            etMedName.requestFocus();
            return;
        }

        double mrp;
        try {
            mrp = Double.parseDouble(mrpStr);
        } catch (NumberFormatException e) {
            etMedMrp.setError("Enter valid MRP");
            etMedMrp.requestFocus();
            return;
        }

        if (mrp <= 0) {
            etMedMrp.setError("MRP must be greater than 0");
            etMedMrp.requestFocus();
            return;
        }

        double disc = 0.0;
        if (!discStr.isEmpty()) {
            try {
                disc = Double.parseDouble(discStr);
            } catch (NumberFormatException e) {
                etMedDiscount.setError("Invalid discount");
                etMedDiscount.requestFocus();
                return;
            }
        }

        int stock;
        try {
            stock = Integer.parseInt(stockStr);
        } catch (NumberFormatException e) {
            etMedStock.setError("Enter valid stock quantity");
            etMedStock.requestFocus();
            return;
        }

        if (stock < 0) {
            etMedStock.setError("Stock cannot be negative");
            etMedStock.requestFocus();
            return;
        }

        final String fName = name;
        final String fGeneric = generic;
        final String fCompany = company;
        final String fPack = packSize;
        final String fMrp = String.valueOf(mrp);
        final String fDisc = String.valueOf(disc);
        final String fStock = String.valueOf(stock);

        btnSaveMedicine.setEnabled(false);

        StringRequest req = new StringRequest(
                Request.Method.POST,
                ADD_MEDICINE_URL,
                response -> {
                    btnSaveMedicine.setEnabled(true);
                    String clean = response == null ? "" : response.trim();
                    int idx = clean.indexOf("{");
                    if (idx > 0) clean = clean.substring(idx);

                    try {
                        JSONObject obj = new JSONObject(clean);
                        Toast.makeText(this, obj.optString("message", "Done"), Toast.LENGTH_SHORT).show();
                        if (!obj.optBoolean("error", true)) {
                            setResult(RESULT_OK);
                            finish();
                        }
                    } catch (JSONException e) {
                        Log.e(TAG, "Add medicine JSON error: " + response, e);
                        Toast.makeText(this, "Invalid server response", Toast.LENGTH_SHORT).show();
                    }
                },
                err -> {
                    btnSaveMedicine.setEnabled(true);
                    Toast.makeText(this, "Network error saving medicine", Toast.LENGTH_SHORT).show();
                }
        ) {
            @Override
            protected Map<String, String> getParams() {
                Map<String, String> params = new HashMap<>();
                params.put("role", currentRole);
                params.put("name", fName);
                params.put("generic_name", fGeneric);
                params.put("company_name", fCompany);
                params.put("pack_size", fPack);
                params.put("mrp", fMrp);
                params.put("default_discount", fDisc);
                params.put("stock", fStock);
                return params;
            }
        };

        req.setRetryPolicy(new DefaultRetryPolicy(15000, 0, DefaultRetryPolicy.DEFAULT_BACKOFF_MULT));
        Volley.newRequestQueue(this).add(req);
    }

    private String textOf(TextInputEditText et) {
        return et != null && et.getText() != null ? et.getText().toString().trim() : "";
    }
}