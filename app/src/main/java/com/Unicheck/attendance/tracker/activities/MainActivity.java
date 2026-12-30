package com.Unicheck.attendance.tracker.activities;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.appcompat.widget.Toolbar;
import androidx.compose.ui.platform.ComposeView;
import com.Unicheck.attendance.tracker.R;
import com.Unicheck.attendance.tracker.database.DatabaseHelper;
import com.Unicheck.attendance.tracker.models.ClassModel;
import com.Unicheck.attendance.tracker.network.ApiClient;
import com.Unicheck.attendance.tracker.sync.SyncManager;
import com.Unicheck.attendance.tracker.ui.ComposeHost;
import com.Unicheck.attendance.tracker.ui.screens.MainComposeController;
import com.Unicheck.attendance.tracker.utils.DateUtils;
import com.Unicheck.attendance.tracker.utils.SessionManager;
import java.util.ArrayList;
import java.util.List;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class MainActivity extends BaseActivity {
    private SessionManager session;
    private DatabaseHelper db;
    private List<ClassModel> classList;
    // Phase 3b Material 3 migration (docs/MIGRATION_PLAN.md): replaces the
    // old tvWelcome/tvSyncBadge/tvStats/btnUpload/swipeRefresh View fields
    // and the ClassAdapter — see MainComposeController's doc comment.
    private MainComposeController uiController;

    @Override
    protected boolean isStatusBarLight() {
        return false; // Dark blue toolbar needs light icons
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        // Phase 3b: activity_main_m3.xml keeps the native Toolbar (so the
        // existing overflow menu / logout keeps working unchanged — see
        // that layout's doc comment) and hosts the Compose dashboard body
        // in a ComposeView. activity_main.xml is left in place, unused but
        // not deleted, same as the Splash/Login migrations.
        setContentView(R.layout.activity_main_m3);
        setupInsets(findViewById(android.R.id.content));
        setSupportActionBar((Toolbar) findViewById(R.id.toolbar));

        session = new SessionManager(this);
        db = new DatabaseHelper(this);
        classList = new ArrayList<>();
        uiController = new MainComposeController();

        uiController.setWelcomeText("Hello, " + session.getFullName() + " 👋");

        ComposeView dashboardComposeView = findViewById(R.id.dashboardComposeView);
        ComposeHost.setDashboardContent(
            dashboardComposeView,
            uiController,
            this::refreshData,
            cls -> {
                Intent i = new Intent(this, ClassDetailActivity.class);
                i.putExtra("class_id", cls.getId());
                i.putExtra("class_name", cls.getClassName());
                i.putExtra("section", cls.getSection());
                startActivity(i);
            },
            () -> startActivity(new Intent(this, CreateClassActivity.class)),
            () -> startActivity(new Intent(this, AttendanceHistoryActivity.class)),
            this::showMyRoutine,
            this::doUpload
        );
    }

    private void refreshData() {
        uiController.setRefreshing(true);
        new SyncManager(this).fullRestoreFromCloud(session.getUserId(), new SyncManager.RestoreCallback() {
            @Override public void onSuccess(int classes, int students, int attendance) {
                runOnUiThread(() -> {
                    uiController.setRefreshing(false);
                    reloadLocalData();
                });
            }
            @Override public void onFailure(String msg) {
                runOnUiThread(() -> {
                    uiController.setRefreshing(false);
                    Toast.makeText(MainActivity.this, msg, Toast.LENGTH_SHORT).show();
                    reloadLocalData();
                });
            }
        });
    }

    private void reloadLocalData() {
        classList.clear();
        classList.addAll(db.getClassesByOwner(session.getUserId()));
        uiController.setClasses(new ArrayList<>(classList));
        uiController.setLoaded(true);
        updateStats();
        updateSyncBadge();
    }

    /**
     * "routines_select_relevant" RLS (003_roles_and_academic_system.sql)
     * already scopes an unfiltered GET /rest/v1/routines to this teacher's
     * own courses (teacher_id = auth.uid()) — no client-side filter needed.
     */
    private void showMyRoutine() {
        if (!com.Unicheck.attendance.tracker.utils.NetworkUtils.isConnected(this)) {
            Toast.makeText(this, "Internet required to load your routine.", Toast.LENGTH_SHORT).show();
            return;
        }
        java.util.Map<String, String> courseNameById = new java.util.HashMap<>();
        for (ClassModel c : classList) courseNameById.put(c.getId(), c.getClassName());

        ApiClient.getApi(this).getAllVisibleRoutines().enqueue(new Callback<List<com.Unicheck.attendance.tracker.network.RoutineResponse>>() {
            @Override public void onResponse(Call<List<com.Unicheck.attendance.tracker.network.RoutineResponse>> call,
                                              Response<List<com.Unicheck.attendance.tracker.network.RoutineResponse>> resp) {
                List<com.Unicheck.attendance.tracker.network.RoutineResponse> mine = new ArrayList<>();
                if (resp.isSuccessful() && resp.body() != null) mine.addAll(resp.body());
                if (mine.isEmpty()) {
                    Toast.makeText(MainActivity.this, "No routine has been scheduled for your courses yet. An admin sets this up in Routine Management.", Toast.LENGTH_LONG).show();
                    return;
                }
                String[] dayNames = {"Sunday","Monday","Tuesday","Wednesday","Thursday","Friday","Saturday"};
                StringBuilder sb = new StringBuilder();
                for (com.Unicheck.attendance.tracker.network.RoutineResponse r : mine) {
                    String day = (r.getDayOfWeek() >= 0 && r.getDayOfWeek() < dayNames.length) ? dayNames[r.getDayOfWeek()] : "?";
                    String courseName = courseNameById.getOrDefault(r.getCourseId(), "Unknown course");
                    String room = (r.getRoom() != null && !r.getRoom().isEmpty()) ? " • " + r.getRoom() : "";
                    String start = r.getStartTime() != null && r.getStartTime().length() >= 5 ? r.getStartTime().substring(0, 5) : "";
                    String end = r.getEndTime() != null && r.getEndTime().length() >= 5 ? r.getEndTime().substring(0, 5) : "";
                    sb.append(courseName).append("\n").append(day).append("  ").append(start).append("–").append(end).append(room).append("\n\n");
                }
                new AlertDialog.Builder(MainActivity.this)
                    .setTitle("My Teaching Routine")
                    .setMessage(sb.toString().trim())
                    .setPositiveButton("OK", null)
                    .show();
            }
            @Override public void onFailure(Call<List<com.Unicheck.attendance.tracker.network.RoutineResponse>> call, Throwable t) {
                Toast.makeText(MainActivity.this, "Couldn't load routine: " + t.getMessage(), Toast.LENGTH_LONG).show();
            }
        });
    }

    @Override protected void onResume() {
        super.onResume();
        reloadLocalData();
    }

    private void updateStats() {
        int cls = classList.size();
        int stu = db.getTotalStudentsForTeacher(session.getUserId());
        int today = db.getTodayAttendanceCount(session.getUserId(), DateUtils.getCurrentDate());
        uiController.setStatsText("Classes: " + cls + "   |   Students: " + stu + "   |   Today marked: " + today);
    }

    private void updateSyncBadge() {
        String ownerId = session.getUserId();
        // Phase 6: include NFC cards, attendance sessions, and scan logs in the pending count.
        int n = db.getUnsyncedCount(ownerId)
                + db.getUnsyncedNfcCards(ownerId).size()
                + db.getUnsyncedSessions(ownerId).size()
                + db.getUnsyncedScanLogs(ownerId).size();
        // Button stays tappable even at 0 pending — disabling it read as "broken"
        // to users. Tapping with nothing to sync just shows a friendly toast.
        int conflicts = db.countSyncConflicts(ownerId);
        String text;
        if (n == 0 && conflicts == 0) text = "✓ All backed up";
        else if (conflicts == 0) text = n + " pending backup";
        else text = (n == 0 ? "" : n + " pending · ") + conflicts
                + " conflict(s): card or session already used on another device";
        uiController.setSyncBadge(text, n == 0 && conflicts == 0);
    }

    private void doUpload() {
        ProgressDialog pd = new ProgressDialog(this);
        pd.setMessage("Backing up classes, students & attendance…"); pd.setCancelable(false); pd.show();
        // backupAll pushes classes, then students, then attendance — a FULL
        // backup, not just attendance, so everything you've entered is safe
        // in Supabase the moment you press this button.
        new SyncManager(this).backupAll(session.getUserId(), new SyncManager.SyncCallback() {
            @Override public void onSuccess(int count) {
                pd.dismiss();
                runOnUiThread(() -> { Toast.makeText(MainActivity.this, count==0?"Already backed up!":"Backed up "+count+" item(s)!",Toast.LENGTH_LONG).show(); updateSyncBadge(); });
            }
            @Override public void onFailure(String msg) {
                pd.dismiss();
                runOnUiThread(() -> new AlertDialog.Builder(MainActivity.this).setTitle("Backup Failed").setMessage(msg).setPositiveButton("OK",null).show());
            }
        });
    }

    @Override public boolean onCreateOptionsMenu(Menu m){ getMenuInflater().inflate(R.menu.menu_main,m); return true; }
    @Override public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if(item.getItemId()==R.id.action_logout){ performLogout(); return true; }
        return super.onOptionsItemSelected(item);
    }

    /**
     * Clears the local session immediately (so the UI can't be used further
     * regardless of network state) and, best-effort, tells Supabase to
     * revoke the refresh token server-side too. If the network call fails
     * (no internet, etc.) the local logout still already happened — a
     * refresh token that can't reach the server to be revoked will simply
     * expire naturally on its own schedule, which is an acceptable tradeoff
     * for a free-tier app with no background retry job.
     */
    private void performLogout() {
        String accessToken = session.getAccessToken();
        session.logout();
        startActivity(new Intent(this, LoginActivity.class));
        finish();
        if (!accessToken.isEmpty()) {
            ApiClient.getAuthApi().signOut("Bearer " + accessToken)
                .enqueue(new Callback<Void>() {
                    @Override public void onResponse(Call<Void> call, Response<Void> resp) { /* best-effort, nothing to do either way */ }
                    @Override public void onFailure(Call<Void> call, Throwable t) { /* best-effort, nothing to do either way */ }
                });
        }
    }
}
