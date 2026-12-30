package com.Unicheck.attendance.tracker.adapters;
import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;
import com.Unicheck.attendance.tracker.R;
import com.Unicheck.attendance.tracker.models.StudentAttendanceSummary;
import java.util.List;
import java.util.Locale;

public class AttendanceHistoryAdapter extends RecyclerView.Adapter<AttendanceHistoryAdapter.VH> {
    private final List<StudentAttendanceSummary> list;
    /** Fired when a teacher taps a student row — used to trigger that student's attendance-history PDF (Feature 3). */
    public interface OnStudentClick { void onClick(StudentAttendanceSummary s); }
    private final OnStudentClick onClick;

    public AttendanceHistoryAdapter(List<StudentAttendanceSummary> l){ this(l, null); }
    public AttendanceHistoryAdapter(List<StudentAttendanceSummary> l, OnStudentClick onClick){ list=l; this.onClick=onClick; }
    @NonNull @Override public VH onCreateViewHolder(@NonNull ViewGroup p,int vt){
        return new VH(LayoutInflater.from(p.getContext()).inflate(R.layout.item_attendance_history,p,false)); }
    @Override public void onBindViewHolder(@NonNull VH h,int pos){
        StudentAttendanceSummary s=list.get(pos);
        h.tvName.setText(s.getStudentName());
        h.tvId.setText("ID: "+s.getRollNumber());
        h.tvDays.setText(s.getPresentDays()+" / "+s.getTotalDays()+" classes");
        h.tvPct.setText(String.format(Locale.getDefault(),"%.1f%%",s.getPercentage()));
        int pct=(int)s.getPercentage();
        h.pb.setProgress(pct);
        int colorRes = pct>=75 ? R.color.present_green : pct>=50 ? R.color.amber : R.color.absent_red;
        int color = ContextCompat.getColor(h.itemView.getContext(), colorRes);
        h.pb.setProgressTintList(ColorStateList.valueOf(color));
        h.tvPct.setTextColor(color);
        // Warning badge
        h.tvWarn.setVisibility(pct<75 ? View.VISIBLE : View.GONE);
        if (onClick != null) {
            h.itemView.setOnClickListener(v -> onClick.onClick(s));
        }
    }
    @Override public int getItemCount(){return list.size();}
    static class VH extends RecyclerView.ViewHolder{
        TextView tvName,tvId,tvDays,tvPct,tvWarn; ProgressBar pb;
        VH(View v){super(v);tvName=v.findViewById(R.id.tvStudentName);tvId=v.findViewById(R.id.tvStudentId);
                   tvDays=v.findViewById(R.id.tvDaysCount);tvPct=v.findViewById(R.id.tvPercentage);
                   pb=v.findViewById(R.id.progressAttendance);tvWarn=v.findViewById(R.id.tvWarnLow);}
    }
}
