// ===============================
// FILE: TeacherManagementActivity.java
// PURPOSE: Admin-only screen listing every teacher/admin account, with the
//          ability to promote a teacher to admin (or demote back), and to
//          drill into a teacher's courses (see AdminTeacherCoursesActivity).
//
// NOTE: there is no "invite/create teacher" button here — see the comment
// on admin_set_staff_role() in supabase/003_roles_and_academic_system.sql
// for why. Teachers self-register via the normal Register screen; this
// screen is where an admin grants/revokes admin-level access to an
// EXISTING account. New teacher accounts simply appear here automatically
// once someone registers with the Teacher role selected.
// ===============================
package com.Unicheck.attendance.tracker.activities;

import android.app.ProgressDialog;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.Toolbar;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.Unicheck.attendance.tracker.R;
import com.Unicheck.attendance.tracker.adapters.StaffAdapter;
import com.Unicheck.attendance.tracker.network.AdminSetStaffRoleRequest;
import com.Unicheck.attendance.tracker.network.ApiClient;
import com.Unicheck.attendance.tracker.network.ProfileResponse;
import com.Unicheck.attendance.tracker.utils.NetworkUtils;
import com.Unicheck.attendance.tracker.utils.SessionManager;

import java.util.ArrayList;
import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

public class TeacherManagementActivity extends BaseActivity {

    private RecyclerView recycler;
    private TextView tvCount, tvEmptyState;
    private SwipeRefreshLayout swipeRefresh;
    private StaffAdapter adapter;
    private final List<ProfileResponse> staff = new ArrayList<>();
    private SessionManager session;

    @Override
    protected boolean isStatusBarLight() {
        return false;
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_teacher_management);
        setupInsets(findViewById(android.R.id.content));
        setSupportActionBar((Toolbar) findViewById(R.id.toolbar));
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setTitle("Teacher Management");
        }

        session = new SessionManager(this);
        recycler = findViewById(R.id.recyclerTeachers);
        tvCount = findViewById(R.id.tvCount);
        tvEmptyState = findViewById(R.id.tvEmptyState);
        swipeRefresh = findViewById(R.id.swipeRefresh);

        adapter = new StaffAdapter(staff, new StaffAdapter.Callbacks() {
            @Override public void onOpenCourses(ProfileResponse s) {
                if (!"teacher".equals(s.getRole())) {
                    Toast.makeText(TeacherManagementActivity.this, "Admin accounts don't own courses.", Toast.LENGTH_SHORT).show();
                    return;
                }
                android.content.Intent i = new android.content.Intent(TeacherManagementActivity.this, AdminTeacherCoursesActivity.class);
                i.putExtra("teacher_id", s.getId());
                i.putExtra("teacher_name", s.getFullName());
                startActivity(i);
            }
            @Override public void onChangeRole(ProfileResponse s) { confirmRoleChange(s); }
        });
        recycler.setLayoutManager(new LinearLayoutManager(this));
        recycler.setAdapter(adapter);

        swipeRefresh.setOnRefreshListener(this::loadStaff);
        swipeRefresh.setColorSchemeResources(R.color.primary);
        swipeRefresh.setProgressBackgroundColorSchemeResource(R.color.surface);
    }

    @Override protected void onResume() {
        super.onResume();
        loadStaff();
    }

    private void loadStaff() {
        if (!NetworkUtils.isConnected(this)) {
            swipeRefresh.setRefreshing(false);
            Toast.makeText(this, "Internet required to load staff accounts.", Toast.LENGTH_SHORT).show();
            return;
        }
        swipeRefresh.setRefreshing(true);
        ApiClient.getApi(this).getMyProfile().enqueue(new Callback<List<ProfileResponse>>() {
            @Override public void onResponse(Call<List<ProfileResponse>> call, Response<List<ProfileResponse>> resp) {
                swipeRefresh.setRefreshing(false);
                staff.clear();
                if (resp.isSuccessful() && resp.body() != null) {
                    for (ProfileResponse p : resp.body()) {
                        if ("teacher".equals(p.getRole()) || "admin".equals(p.getRole())) {
                            staff.add(p);
                        }
                    }
                }
                adapter.notifyDataSetChanged();
                tvCount.setText(staff.size() + (staff.size() == 1 ? " staff account" : " staff accounts"));
                boolean empty = staff.isEmpty();
                tvEmptyState.setVisibility(empty ? android.view.View.VISIBLE : android.view.View.GONE);
                recycler.setVisibility(empty ? android.view.View.GONE : android.view.View.VISIBLE);
            }
            @Override public void onFailure(Call<List<ProfileResponse>> call, Throwable t) {
                swipeRefresh.setRefreshing(false);
                Toast.makeText(TeacherManagementActivity.this, "Couldn't load staff: " + t.getMessage(), Toast.LENGTH_LONG).show();
            }
        });
    }

    private void confirmRoleChange(ProfileResponse s) {
        boolean isCurrentlyAdmin = "admin".equals(s.getRole());
        String targetRole = isCurrentlyAdmin ? "teacher" : "admin";
        String action = isCurrentlyAdmin ? "Revoke admin access from " : "Grant admin access to ";

        if (s.getId().equals(session.getUserId()) && isCurrentlyAdmin) {
            new AlertDialog.Builder(this)
                .setTitle("Can't remove your own admin access here")
                .setMessage("To avoid accidentally locking yourself out of admin tools, self-demotion isn't available from this screen.")
                .setPositiveButton("OK", null)
                .show();
            return;
        }

        new AlertDialog.Builder(this)
            .setTitle(action + s.getFullName() + "?")
            .setMessage(isCurrentlyAdmin
                ? s.getFullName() + " will go back to a regular teacher account."
                : s.getFullName() + " will be able to access admin tools like this one.")
            .setPositiveButton(isCurrentlyAdmin ? "Revoke" : "Grant", (d, w) -> performRoleChange(s, targetRole))
            .setNegativeButton("Cancel", null)
            .show();
    }

    private void performRoleChange(ProfileResponse s, String newRole) {
        ProgressDialog pd = new ProgressDialog(this);
        pd.setMessage("Updating role..."); pd.setCancelable(false); pd.show();

        ApiClient.getApi(this).setStaffRole(new AdminSetStaffRoleRequest(s.getId(), newRole))
            .enqueue(new Callback<Void>() {
                @Override public void onResponse(Call<Void> call, Response<Void> resp) {
                    pd.dismiss();
                    if (resp.isSuccessful()) {
                        Toast.makeText(TeacherManagementActivity.this, "Updated successfully.", Toast.LENGTH_SHORT).show();
                        loadStaff();
                    } else {
                        Toast.makeText(TeacherManagementActivity.this,
                            "Couldn't update role: " + com.Unicheck.attendance.tracker.network.PostgrestErrorParser.parse(resp, "update role"), 
                            Toast.LENGTH_LONG).show();
                    }
                }
                @Override public void onFailure(Call<Void> call, Throwable t) {
                    pd.dismiss();
                    Toast.makeText(TeacherManagementActivity.this, "Network error: " + t.getMessage(), Toast.LENGTH_LONG).show();
                }
            });
    }

    @Override public boolean onCreateOptionsMenu(Menu m) { return true; } // no menu items needed here
    @Override public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == android.R.id.home) { finish(); return true; }
        return super.onOptionsItemSelected(item);
    }
    @Override public boolean onSupportNavigateUp() { finish(); return true; }
}
