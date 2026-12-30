package com.Unicheck.attendance.tracker.activities;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.widget.Toolbar;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.Unicheck.attendance.tracker.R;
import com.Unicheck.attendance.tracker.adapters.StaffAdapter;
import com.Unicheck.attendance.tracker.network.ApiClient;
import com.Unicheck.attendance.tracker.network.ProfileResponse;
import com.Unicheck.attendance.tracker.utils.NetworkUtils;

import java.util.ArrayList;
import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class AdminAttendanceRatioActivity extends BaseActivity {

    private RecyclerView recycler;
    private TextView tvCount, tvEmptyState;
    private SwipeRefreshLayout swipeRefresh;
    private StaffAdapter adapter;
    private final List<ProfileResponse> teachers = new ArrayList<>();

    @Override
    protected boolean isStatusBarLight() {
        return false;
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_admin_attendance_ratio);
        setupInsets(findViewById(android.R.id.content));
        
        Toolbar tb = findViewById(R.id.toolbar);
        setSupportActionBar(tb);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setTitle("Attendance Ratio");
        }

        recycler = findViewById(R.id.recyclerTeachers);
        tvCount = findViewById(R.id.tvCount);
        tvEmptyState = findViewById(R.id.tvEmptyState);
        swipeRefresh = findViewById(R.id.swipeRefresh);

        // Reusing StaffAdapter but we'll hide the promote action in its item layout if needed
        // or just ignore the role change callback.
        adapter = new StaffAdapter(teachers, new StaffAdapter.Callbacks() {
            @Override public void onOpenCourses(ProfileResponse staff) {
                if (!"teacher".equals(staff.getRole())) {
                    Toast.makeText(AdminAttendanceRatioActivity.this, "Only teachers have attendance ratios.", Toast.LENGTH_SHORT).show();
                    return;
                }
                Intent i = new Intent(AdminAttendanceRatioActivity.this, AdminTeacherRatioActivity.class);
                i.putExtra("teacher_id", staff.getId());
                i.putExtra("teacher_name", staff.getFullName());
                startActivity(i);
            }
            @Override public void onChangeRole(ProfileResponse staff) {
                // Not needed for this feature
            }
        });
        adapter.setShowAction(false);

        recycler.setLayoutManager(new LinearLayoutManager(this));
        recycler.setAdapter(adapter);

        swipeRefresh.setOnRefreshListener(this::loadTeachers);
        swipeRefresh.setColorSchemeResources(R.color.primary);
        swipeRefresh.setProgressBackgroundColorSchemeResource(R.color.surface);
        
        loadTeachers();
    }

    private void loadTeachers() {
        if (!NetworkUtils.isConnected(this)) {
            swipeRefresh.setRefreshing(false);
            Toast.makeText(this, "Internet required to load teachers.", Toast.LENGTH_SHORT).show();
            return;
        }
        swipeRefresh.setRefreshing(true);
        ApiClient.getApi(this).getMyProfile().enqueue(new Callback<List<ProfileResponse>>() {
            @Override public void onResponse(Call<List<ProfileResponse>> call, Response<List<ProfileResponse>> resp) {
                swipeRefresh.setRefreshing(false);
                teachers.clear();
                if (resp.isSuccessful() && resp.body() != null) {
                    for (ProfileResponse p : resp.body()) {
                        if ("teacher".equals(p.getRole())) {
                            teachers.add(p);
                        }
                    }
                }
                adapter.notifyDataSetChanged();
                tvCount.setText(teachers.size() + (teachers.size() == 1 ? " teacher found" : " teachers found"));
                boolean empty = teachers.isEmpty();
                tvEmptyState.setVisibility(empty ? View.VISIBLE : View.GONE);
                recycler.setVisibility(empty ? View.GONE : View.VISIBLE);
            }
            @Override public void onFailure(Call<List<ProfileResponse>> call, Throwable t) {
                swipeRefresh.setRefreshing(false);
                Toast.makeText(AdminAttendanceRatioActivity.this, "Error: " + t.getMessage(), Toast.LENGTH_LONG).show();
            }
        });
    }

    @Override public boolean onSupportNavigateUp() {
        finish();
        return true;
    }
}
