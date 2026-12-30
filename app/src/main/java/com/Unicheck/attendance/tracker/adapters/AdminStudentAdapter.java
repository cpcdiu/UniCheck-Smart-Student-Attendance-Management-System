package com.Unicheck.attendance.tracker.adapters;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.Unicheck.attendance.tracker.R;
import com.Unicheck.attendance.tracker.models.AdminStudentRow;
import com.Unicheck.attendance.tracker.utils.AttendanceCalculator;
import java.util.List;

public class AdminStudentAdapter extends RecyclerView.Adapter<AdminStudentAdapter.VH> {
    private final List<AdminStudentRow> list;
    private double goodThreshold = 80.0, warningThreshold = 75.0, criticalThreshold = 40.0;

    public AdminStudentAdapter(List<AdminStudentRow> list) { this.list = list; }
    public void setThresholds(double good, double warning, double critical) {
        goodThreshold = good; warningThreshold = warning; criticalThreshold = critical;
    }

    @NonNull @Override public VH onCreateViewHolder(@NonNull ViewGroup p, int vt) {
        return new VH(LayoutInflater.from(p.getContext()).inflate(R.layout.item_admin_student, p, false));
    }
    @Override public void onBindViewHolder(@NonNull VH h, int pos) {
        AdminStudentRow s = list.get(pos);
        h.tvName.setText(s.studentName);
        h.tvId.setText("ID: " + s.studentIdNumber);
        if (s.total > 0) {
            double pct = AttendanceCalculator.percentage(s.present, s.total);
            AttendanceCalculator.Status status = AttendanceCalculator.statusFor(s.present, s.total, goodThreshold, warningThreshold, criticalThreshold);
            h.tvPercent.setText(Math.round(pct) + "%");
            int color;
            switch (status) {
                case GOOD: color = R.color.present_green; break;
                case WARNING: color = R.color.amber; break;
                default: color = R.color.absent_red; break;
            }
            h.tvPercent.setTextColor(h.itemView.getResources().getColor(color, null));
        } else {
            h.tvPercent.setText("No records");
            h.tvPercent.setTextColor(h.itemView.getResources().getColor(R.color.text_secondary, null));
        }
    }
    @Override public int getItemCount() { return list.size(); }

    static class VH extends RecyclerView.ViewHolder {
        TextView tvName, tvId, tvPercent;
        VH(View v) {
            super(v);
            tvName = v.findViewById(R.id.tvStudentName);
            tvId = v.findViewById(R.id.tvStudentIdNumber);
            tvPercent = v.findViewById(R.id.tvStudentAttendancePercent);
        }
    }
}
