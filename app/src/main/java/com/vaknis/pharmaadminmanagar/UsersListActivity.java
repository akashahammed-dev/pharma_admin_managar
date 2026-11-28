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

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class UsersListActivity extends AppCompatActivity {

    private static final String TAG = "USERS_LIST";
    private static final String GET_USERS_URL = "http://192.168.0.193:8888/api/pharma/get_users.php";

    private RecyclerView rvUsers;
    private TextView tvUsersCount, tvEmptyUsers;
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

        UserModel(int id, String name, String username, String phone, String role, int totalCustomers, int totalOrders, String totalDue) {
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

        fetchUsers();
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
                    String clean = response == null ? "" : response.trim();
                    int idx = clean.indexOf("{");
                    if (idx > 0) clean = clean.substring(idx);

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
                        tvUsersCount.setText(userList.size() + " users • Tap any user for details");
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

            String contact = "";
            if (!item.username.isEmpty() && !item.phone.isEmpty()) {
                contact = item.username + " • " + item.phone;
            } else if (!item.username.isEmpty()) {
                contact = item.username;
            } else if (!item.phone.isEmpty()) {
                contact = item.phone;
            } else {
                contact = "ID: " + item.id;
            }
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