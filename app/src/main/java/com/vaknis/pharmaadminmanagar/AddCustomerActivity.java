package com.vaknis.pharmaadminmanagar;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.android.volley.DefaultRetryPolicy;
import com.android.volley.Request;
import com.android.volley.RequestQueue;
import com.android.volley.toolbox.StringRequest;
import com.android.volley.toolbox.Volley;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.HashMap;
import java.util.Map;

public class AddCustomerActivity extends AppCompatActivity {

    private static final String TAG = "ADD_CUSTOMER";
    private static final String ADD_CUSTOMER_URL = "http://192.168.0.193:8888/api/pharma/add_customer.php";

    private TextInputEditText etBusinessName, etOwnerName, etPhone, etLocation, etLandmark, etDiscount, etNotes;
    private TextView tvDiscountPreview;
    private MaterialButton btnSaveCustomer;
    private int currentUserId = -1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_add_customer);

        SharedPreferences prefs = getSharedPreferences(Login_Activity.PREF_NAME, Context.MODE_PRIVATE);
        currentUserId = prefs.getInt(Login_Activity.KEY_USER_ID, -1);

        etBusinessName = findViewById(R.id.etBusinessName);
        etOwnerName = findViewById(R.id.etOwnerName);
        etPhone = findViewById(R.id.etPhone);
        etLocation = findViewById(R.id.etLocation);
        etLandmark = findViewById(R.id.etLandmark);
        etDiscount = findViewById(R.id.etDiscount);
        etNotes = findViewById(R.id.etNotes);
        tvDiscountPreview = findViewById(R.id.tvDiscountPreview);
        btnSaveCustomer = findViewById(R.id.btnSaveCustomer);

        setupDiscountLivePreview();
        btnSaveCustomer.setOnClickListener(v -> saveCustomer());
    }

    private void setupDiscountLivePreview() {
        etDiscount.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                String val = s != null ? s.toString().trim() : "";
                if (val.isEmpty() || ".".equals(val)) {
                    tvDiscountPreview.setText("0% Discount");
                } else {
                    tvDiscountPreview.setText(val + "% Discount");
                }
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
    }

    private void saveCustomer() {
        String businessName = etBusinessName.getText() != null ? etBusinessName.getText().toString().trim() : "";
        String ownerName = etOwnerName.getText() != null ? etOwnerName.getText().toString().trim() : "";
        String phone = etPhone.getText() != null ? etPhone.getText().toString().trim() : "";
        String location = etLocation.getText() != null ? etLocation.getText().toString().trim() : "";
        String landmark = etLandmark.getText() != null ? etLandmark.getText().toString().trim() : "";
        String discountStr = etDiscount.getText() != null ? etDiscount.getText().toString().trim() : "";
        String notes = etNotes.getText() != null ? etNotes.getText().toString().trim() : "";

        if (businessName.isEmpty()) {
            etBusinessName.setError("Business Name is required");
            etBusinessName.requestFocus();
            Toast.makeText(this, "Business Name is required", Toast.LENGTH_SHORT).show();
            return;
        }

        final String discountVal = (discountStr.isEmpty() || ".".equals(discountStr)) ? "0" : discountStr;
        btnSaveCustomer.setEnabled(false);

        StringRequest stringRequest = new StringRequest(
                Request.Method.POST,
                ADD_CUSTOMER_URL,
                response -> {
                    btnSaveCustomer.setEnabled(true);
                    Log.d(TAG, "ADD_CUSTOMER_RESP: " + response);

                    String cleanJson = response == null ? "" : response.trim();
                    int start = cleanJson.indexOf("{");
                    if (start > 0) {
                        cleanJson = cleanJson.substring(start);
                    }

                    try {
                        JSONObject jsonObject = new JSONObject(cleanJson);
                        boolean error = jsonObject.optBoolean("error", true);
                        String message = jsonObject.optString("message", "No message returned");
                        Toast.makeText(AddCustomerActivity.this, message, Toast.LENGTH_SHORT).show();

                        if (!error) {
                            setResult(RESULT_OK);
                            finish();
                        }
                    } catch (JSONException e) {
                        Log.e(TAG, "JSON Parse Error. Raw response: " + response, e);
                        Toast.makeText(AddCustomerActivity.this, "Invalid server response", Toast.LENGTH_SHORT).show();
                    }
                },
                volleyError -> {
                    btnSaveCustomer.setEnabled(true);
                    String err = volleyError.getMessage() != null ? volleyError.getMessage() : volleyError.toString();
                    Log.e(TAG, "Volley Error: " + err, volleyError);
                    Toast.makeText(AddCustomerActivity.this, "Network error: " + err, Toast.LENGTH_SHORT).show();
                }
        ) {
            @Override
            protected Map<String, String> getParams() {
                Map<String, String> params = new HashMap<>();
                params.put("business_name", businessName);
                params.put("owner_name", ownerName);
                params.put("phone", phone);
                params.put("location", location);
                params.put("landmark", landmark);
                params.put("discount", discountVal);
                params.put("notes", notes);
                params.put("officer_id", String.valueOf(currentUserId));
                return params;
            }
        };

        stringRequest.setRetryPolicy(new DefaultRetryPolicy(15000, 0, DefaultRetryPolicy.DEFAULT_BACKOFF_MULT));
        RequestQueue queue = Volley.newRequestQueue(this);
        queue.add(stringRequest);
    }
}