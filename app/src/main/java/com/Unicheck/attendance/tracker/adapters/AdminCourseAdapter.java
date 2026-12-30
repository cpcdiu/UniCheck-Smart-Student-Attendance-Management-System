package com.Unicheck.attendance.tracker.adapters;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.Unicheck.attendance.tracker.R;
import com.Unicheck.attendance.tracker.models.AdminCourseSummary;
import com.Unicheck.attendance.tracker.utils.AttendanceCalculator;
import java.util.List;

public class AdminCourseAdapter extends RecyclerView.Adapter<AdminCourseAdapter.VH> {
    public interface OnClick { void onClick(AdminCourseSummary c); }
    private final List<AdminCourseSummary> list;
    private final OnClick listener;
    private double goodThreshold = 80.0, warningThreshold = 75.0, criticalThreshold = 40.0;

    public AdminCourseAdapter(List<AdminCourseSummary> list, OnClick l) { this.list = list; listener = l; }
    public void setThresholds(double good, double warning, double critical) {
        goodThreshold = good; warningThreshold = warning; criticalThreshold = critical;
    }

    @NonNull @Override public VH onCreateViewHolder(@NonNull ViewGroup p, int vt) {
        return new VH(LayoutInflater.from(p.getContext()).inflate(R.layout.item_admin_course, p, false));
    }
    @Override public void onBindViewHolder(@NonNull VH h, int pos) {
        AdminCourseSummary c = list.get(pos);
        h.tvCourseName.setText(c.courseName);
        h.tvCourseMeta.setText(c.section != null && !c.section.isEmpty() ? "Section: " + c.section : "No section set");
        h.tvStudentCount.setText(c.studentCount + (c.studentCount == 1 ? " student" : " students"));

        if (c.totalAttendanceRecords > 0) {
            AttendanceCalculator.Status status = AttendanceCalculator.statusFor(
                c.averageAttendancePercent, goodThreshold, warningThreshold, criticalThreshold);
            h.tvAvgAttendance.setText("Avg: " + Math.round(c.averageAttendancePercent) + "%");
            h.tvAvgAttendance.setTextColor(h.itemView.getResources().getColor(colorForStatus(status), null));
        } else {
            h.tvAvgAttendance.setText("No attendance yet");
            h.tvAvgAttendance.setTextColor(h.itemView.getResources().getColor(R.color.text_secondary, null));
        }

        h.itemView.setOnClickListener(v -> listener.onClick(c));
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
        TextView tvCourseName, tvCourseMeta, tvStudentCount, tvAvgAttendance;
        VH(View v) {
            super(v);
            tvCourseName = v.findViewById(R.id.tvCourseName);
            tvCourseMeta = v.findViewById(R.id.tvCourseMeta);
            tvStudentCount = v.findViewById(R.id.tvStudentCount);
            tvAvgAttendance = v.findViewById(R.id.tvAvgAttendance);
        }
    }
}
