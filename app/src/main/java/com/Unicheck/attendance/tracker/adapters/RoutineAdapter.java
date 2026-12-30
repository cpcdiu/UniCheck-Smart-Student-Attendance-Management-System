package com.Unicheck.attendance.tracker.adapters;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.Unicheck.attendance.tracker.R;
import com.Unicheck.attendance.tracker.network.RoutineResponse;
import java.util.List;

public class RoutineAdapter extends RecyclerView.Adapter<RoutineAdapter.VH> {
    public interface OnDelete { void onDelete(RoutineResponse r); }
    private static final String[] DAY_NAMES = {"Sunday","Monday","Tuesday","Wednesday","Thursday","Friday","Saturday"};

    private final List<RoutineResponse> list;
    private final java.util.Map<String, String> courseNameById; // courseId -> display name, supplied by the activity
    private final OnDelete onDelete;

    public RoutineAdapter(List<RoutineResponse> list, java.util.Map<String, String> courseNameById, OnDelete d) {
        this.list = list; this.courseNameById = courseNameById; onDelete = d;
    }

    @NonNull @Override public VH onCreateViewHolder(@NonNull ViewGroup p, int vt) {
        return new VH(LayoutInflater.from(p.getContext()).inflate(R.layout.item_routine, p, false));
    }
    @Override public void onBindViewHolder(@NonNull VH h, int pos) {
        RoutineResponse r = list.get(pos);
        String courseName = courseNameById.getOrDefault(r.getCourseId(), "Unknown course");
        h.tvCourseName.setText(courseName);

        String day = (r.getDayOfWeek() >= 0 && r.getDayOfWeek() < DAY_NAMES.length) ? DAY_NAMES[r.getDayOfWeek()] : "?";
        String time = trimSeconds(r.getStartTime()) + " – " + trimSeconds(r.getEndTime());
        String room = (r.getRoom() != null && !r.getRoom().isEmpty()) ? "  •  " + r.getRoom() : "";
        h.tvSchedule.setText(day + "  •  " + time + room);

        h.btnDelete.setOnClickListener(v -> onDelete.onDelete(r));
    }
    @Override public int getItemCount() { return list.size(); }

    /** Postgres "time" values often come back as "HH:MM:SS" — trims to "HH:MM" for display. */
    private static String trimSeconds(String t) {
        if (t == null) return "";
        return t.length() >= 5 ? t.substring(0, 5) : t;
    }

    static class VH extends RecyclerView.ViewHolder {
        TextView tvCourseName, tvSchedule;
        ImageButton btnDelete;
        VH(View v) {
            super(v);
            tvCourseName = v.findViewById(R.id.tvCourseName);
            tvSchedule = v.findViewById(R.id.tvSchedule);
            btnDelete = v.findViewById(R.id.btnDelete);
        }
    }
}
