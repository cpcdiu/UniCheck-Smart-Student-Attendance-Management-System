package com.Unicheck.attendance.tracker.adapters;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.Unicheck.attendance.tracker.R;
import com.Unicheck.attendance.tracker.network.EnrollmentResponse;
import com.Unicheck.attendance.tracker.utils.AttendanceCalculator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Renders each enrolled course with its real computed attendance
 * percentage (see AttendanceCalculator) and a color matching its status —
 * present_green/amber/absent_red, same palette the rest of the app already
 * uses for present/warning/absent. Courses with no attendance recorded yet
 * show no percentage rather than a fabricated "0%", since 0 total classes
 * isn't the same claim as "0% attendance".
 */
public class EnrolledCourseAdapter extends RecyclerView.Adapter<EnrolledCourseAdapter.VH> {
    public interface OnClick { void onClick(EnrollmentResponse e); }
    private final List<EnrollmentResponse> list;
    private final OnClick listener;
    private Map<String, int[]> attendanceByStudentRowId = new HashMap<>(); // studentRowId -> [present, total]
    private double goodThreshold = 80.0, warningThreshold = 75.0, criticalThreshold = 40.0;

    public EnrolledCourseAdapter(List<EnrollmentResponse> list, OnClick l) { this.list = list; listener = l; }

    /** Called by the activity once attendance has loaded/changed; triggers no redraw itself — caller calls notifyDataSetChanged(). */
    public void setAttendanceCounts(Map<String, int[]> counts) {
        this.attendanceByStudentRowId = counts;
    }

    public void setThresholds(double good, double warning, double critical) {
        this.goodThreshold = good; this.warningThreshold = warning; this.criticalThreshold = critical;
    }

    @NonNull @Override public VH onCreateViewHolder(@NonNull ViewGroup p, int vt) {
        return new VH(LayoutInflater.from(p.getContext()).inflate(R.layout.item_enrolled_course, p, false));
    }
    @Override public void onBindViewHolder(@NonNull VH h, int pos) {
        EnrollmentResponse e = list.get(pos);
        h.tvCourseName.setText(e.getCourseName());
        h.tvCourseCode.setText(e.getCourseSection() != null && !e.getCourseSection().isEmpty()
                ? "Section: " + e.getCourseSection() : "No section set");

        int[] counts = attendanceByStudentRowId.get(e.getStudentRowId());
        int total = counts != null ? counts[1] : 0;
        if (total > 0) {
            int present = counts[0];
            double pct = AttendanceCalculator.percentage(present, total);
            AttendanceCalculator.Status status = AttendanceCalculator.statusFor(present, total, goodThreshold, warningThreshold, criticalThreshold);
            h.tvAttendancePercent.setText(Math.round(pct) + "%");
            h.tvAttendancePercent.setTextColor(h.itemView.getResources().getColor(colorForStatus(status), null));
        } else {
            h.tvAttendancePercent.setText("");
        }

        h.itemView.setOnClickListener(v -> listener.onClick(e));
    }
    @Override public int getItemCount() { return list.size(); }

    private static int colorForStatus(AttendanceCalculator.Status status) {
        switch (status) {
            case GOOD:     return R.color.present_green;
            case WARNING:  return R.color.amber;
            case LOW:
            case CRITICAL:
            default:       return R.color.absent_red;
        }
    }

    static class VH extends RecyclerView.ViewHolder {
        TextView tvCourseName, tvCourseCode, tvAttendancePercent;
        VH(View v) {
            super(v);
            tvCourseName = v.findViewById(R.id.tvCourseName);
            tvCourseCode = v.findViewById(R.id.tvCourseCode);
            tvAttendancePercent = v.findViewById(R.id.tvAttendancePercent);
        }
    }
}
