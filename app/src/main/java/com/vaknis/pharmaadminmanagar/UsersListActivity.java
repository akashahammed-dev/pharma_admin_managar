package com.vaknis.pharmaadminmanagar;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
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
import com.android.volley.toolbox.StringRequest;
import com.android.volley.toolbox.Volley;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class UsersListActivity extends AppCompatActivity {

    private static final String TAG = "USERS_LIST";
    private static final String GET_USERS_URL = "http://192.168.0.193:8888/api/pharma/get_users.php";
    private static final String MANAGE_OFFICER_URL = "http://192.168.0.193:8888/api/pharma/manage_officer.php";

    private RecyclerView rvUsers;
    private TextView tvUsersCount, tvEmptyUsers;
    private ExtendedFloatingActionButton fabAddOfficer;
    private final List<UserModel> userList = new ArrayList<>();
    private UserAdapter adapter;
    private String currentRole = "";

    private static class UserModel {
        final int id;
        final String name;
        final String username;
        final String phone;
        final String role;
        final int totalCustomers;
        final int totalOrders;
        final String totalDue;

        UserModel(int id, String name, String username, String phone, String role,
                  int totalCustomers, int totalOrders, String totalDue) {
            this.id = id;
            this.name = name;
            this.username = username;
            this.phone = phone;
            this.role = role;
            this.totalCustomers = totalCustomers;
            this.totalOrders = totalOrders;
            this.totalDue = totalDue;
        }
    }

    private interface OnUserClickListener {
        void onUserClick(UserModel user);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_users_list);

        SharedPreferences prefs = getSharedPreferences(Login_Activity.PREF_NAME, Context.MODE_PRIVATE);
        currentRole = prefs.getString(Login_Activity.KEY_ROLE, "").trim().toLowerCase(Locale.ROOT);

        if (!"admin".equals(currentRole)) {
            Toast.makeText(this, "Only admin can view users list", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        rvUsers = findViewById(R.id.rvUsers);
        tvUsersCount = findViewById(R.id.tvUsersCount);
        tvEmptyUsers = findViewById(R.id.tvEmptyUsers);
        fabAddOfficer = findViewById(R.id.fabAddOfficer);

        rvUsers.setLayoutManager(new LinearLayoutManager(this));
        adapter = new UserAdapter(userList, user -> {
            Intent intent = new Intent(UsersListActivity.this, UserDetailsActivity.class);
            intent.putExtra(UserDetailsActivity.EXTRA_USER_ID, user.id);
            intent.putExtra(UserDetailsActivity.EXTRA_USER_NAME, user.name);
            intent.putExtra(UserDetailsActivity.EXTRA_USER_USERNAME, user.username);
            intent.putExtra(UserDetailsActivity.EXTRA_USER_PHONE, user.phone);
            intent.putExtra(UserDetailsActivity.EXTRA_USER_ROLE, user.role);
            intent.putExtra(UserDetailsActivity.EXTRA_USER_CUSTOMERS, user.totalCustomers);
            intent.putExtra(UserDetailsActivity.EXTRA_USER_ORDERS, user.totalOrders);
            intent.putExtra(UserDetailsActivity.EXTRA_USER_DUE, user.totalDue);
            startActivity(intent);
        });
        rvUsers.setAdapter(adapter);

        if (fabAddOfficer != null) {
            fabAddOfficer.setOnClickListener(v -> showAddOfficerDialog());
        }

        fetchUsers();
    }

    private void showAddOfficerDialog() {
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        container.setPadding(pad, pad / 2, pad, 0);

        TextInputLayout tilName = new TextInputLayout(this);
        tilName.setHint("Officer Name *");
        TextInputEditText etName = new TextInputEditText(this);
        tilName.addView(etName);

        TextInputLayout tilUsername = new TextInputLayout(this);
        tilUsername.setHint("Username *");
        TextInputEditText etUsername = new TextInputEditText(this);
        tilUsername.addView(etUsername);

        TextInputLayout tilPhone = new TextInputLayout(this);
        tilPhone.setHint("Phone");
        TextInputEditText etPhone = new TextInputEditText(this);
        tilPhone.addView(etPhone);

        TextInputLayout tilPassword = new TextInputLayout(this);
        tilPassword.setHint("Password *");
        TextInputEditText etPassword = new TextInputEditText(this);
        tilPassword.addView(etPassword);

        container.addView(tilName);
        container.addView(tilUsername);
        container.addView(tilPhone);
        container.addView(tilPassword);

        new AlertDialog.Builder(this)
                .setTitle("Add New Officer")
                .setView(container)
                .setPositiveButton("Save", (dialog, which) -> {
                    String name = etName.getText() != null ? etName.getText().toString().trim() : "";
                    String username = etUsername.getText() != null ? etUsername.getText().toString().trim() : "";
                    String phone = etPhone.getText() != null ? etPhone.getText().toString().trim() : "";
                    String password = etPassword.getText() != null ? etPassword.getText().toString().trim() : "";

                    if (name.isEmpty() || username.isEmpty() || password.isEmpty()) {
                        Toast.makeText(this, "Name, username & password are required", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    addOfficerRequest(name, username, phone, password);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void addOfficerRequest(String name, String username, String phone, String password) {
        StringRequest req = new StringRequest(
                Request.Method.POST,
                MANAGE_OFFICER_URL,
                response -> {
                    String clean = cleanJson(response);
                    try {
                        JSONObject obj = new JSONObject(clean);
                        Toast.makeText(this, obj.optString("message", "Done"), Toast.LENGTH_SHORT).show();
                        if (!obj.optBoolean("error", true)) {
                            fetchUsers();
                        }
                    } catch (JSONException e) {
                        Log.e(TAG, "Add officer JSON error: " + response, e);
                        Toast.makeText(this, "Invalid server response", Toast.LENGTH_SHORT).show();
                    }
                },
                err -> Toast.makeText(this, "Network error adding officer", Toast.LENGTH_SHORT).show()
        ) {
            @Override
            protected Map<String, String> getParams() {
                Map<String, String> params = new HashMap<>();
                params.put("role", currentRole);
                params.put("action", "add");
                params.put("name", name);
                params.put("username", username);
                params.put("phone", phone);
                params.put("password", password);
                return params;
            }
        };

        req.setRetryPolicy(new DefaultRetryPolicy(15000, 0, DefaultRetryPolicy.DEFAULT_BACKOFF_MULT));
        Volley.newRequestQueue(this).add(req);
    }

    private void fetchUsers() {
        String url = Uri.parse(GET_USERS_URL).buildUpon()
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
                            Toast.makeText(this, obj.optString("message", "Failed to load users"), Toast.LENGTH_SHORT).show();
                            return;
                        }

                        userList.clear();
                        JSONArray arr = obj.optJSONArray("users");
                        if (arr != null) {
                            for (int i = 0; i < arr.length(); i++) {
                                JSONObject u = arr.getJSONObject(i);
                                userList.add(new UserModel(
                                        u.optInt("id", 0),
                                        u.optString("name", "Unknown"),
                                        u.optString("username", ""),
                                        u.optString("phone", ""),
                                        u.optString("role", "officer"),
                                        u.optInt("total_customers", 0),
                                        u.optInt("total_orders", 0),
                                        u.optString("total_due", "0.00")
                                ));
                            }
                        }

                        adapter.notifyDataSetChanged();
                        tvUsersCount.setText(userList.size() + " users • Tap for info");
                        tvEmptyUsers.setVisibility(userList.isEmpty() ? View.VISIBLE : View.GONE);

                    } catch (JSONException e) {
                        Log.e(TAG, "Users JSON error: " + response, e);
                        Toast.makeText(this, "Invalid server response", Toast.LENGTH_SHORT).show();
                    }
                },
                err -> Toast.makeText(this, "Network error loading users", Toast.LENGTH_SHORT).show()
        );

        req.setRetryPolicy(new DefaultRetryPolicy(15000, 0, DefaultRetryPolicy.DEFAULT_BACKOFF_MULT));
        Volley.newRequestQueue(this).add(req);
    }

    private String cleanJson(String raw) {
        if (raw == null) return "";
        String trimmed = raw.trim();
        int idx = trimmed.indexOf("{");
        return idx > 0 ? trimmed.substring(idx) : trimmed;
    }

    private static class UserAdapter extends RecyclerView.Adapter<UserAdapter.UserVH> {
        private final List<UserModel> items;
        private final OnUserClickListener clickListener;

        UserAdapter(List<UserModel> items, OnUserClickListener clickListener) {
            this.items = items;
            this.clickListener = clickListener;
        }

        @NonNull
        @Override
        public UserVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_user_row, parent, false);
            return new UserVH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull UserVH holder, int position) {
            UserModel item = items.get(position);
            holder.tvUserName.setText(item.name.isEmpty() ? "User #" + item.id : item.name);
            holder.tvUserRoleBadge.setText(item.role.toUpperCase(Locale.ROOT));

            String contact = !item.username.isEmpty() && !item.phone.isEmpty()
                    ? item.username + " • " + item.phone
                    : (!item.username.isEmpty() ? item.username : (!item.phone.isEmpty() ? item.phone : "ID: " + item.id));
            holder.tvUserContact.setText(contact);

            holder.tvUserStats.setText(String.format(
                    Locale.US,
                    "Pharmacies: %d • Orders: %d • Due: ৳ %s",
                    item.totalCustomers, item.totalOrders, item.totalDue
            ));

            holder.itemView.setOnClickListener(v -> {
                int pos = holder.getAdapterPosition();
                if (pos != RecyclerView.NO_POSITION && clickListener != null) {
                    clickListener.onUserClick(items.get(pos));
                }
            });
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        static class UserVH extends RecyclerView.ViewHolder {
            final TextView tvUserName, tvUserRoleBadge, tvUserContact, tvUserStats;

            UserVH(@NonNull View itemView) {
                super(itemView);
                tvUserName = itemView.findViewById(R.id.tvUserName);
                tvUserRoleBadge = itemView.findViewById(R.id.tvUserRoleBadge);
                tvUserContact = itemView.findViewById(R.id.tvUserContact);
                tvUserStats = itemView.findViewById(R.id.tvUserStats);
            }
        }
    }
}