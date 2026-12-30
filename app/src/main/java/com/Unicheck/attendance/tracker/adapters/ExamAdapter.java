package com.Unicheck.attendance.tracker.adapters;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.Unicheck.attendance.tracker.R;
import com.Unicheck.attendance.tracker.network.ExamResponse;
import java.util.List;
import java.util.Map;

public class ExamAdapter extends RecyclerView.Adapter<ExamAdapter.VH> {
    public interface OnDelete { void onDelete(ExamResponse e); }
    private final List<ExamResponse> list;
    private final Map<String, String> courseNameById;
    private final OnDelete onDelete;

    public ExamAdapter(List<ExamResponse> list, Map<String, String> courseNameById, OnDelete d) {
        this.list = list; this.courseNameById = courseNameById; onDelete = d;
    }

    @NonNull @Override public VH onCreateViewHolder(@NonNull ViewGroup p, int vt) {
        return new VH(LayoutInflater.from(p.getContext()).inflate(R.layout.item_exam, p, false));
    }
    @Override public void onBindViewHolder(@NonNull VH h, int pos) {
        ExamResponse e = list.get(pos);
        h.tvCourseName.setText(courseNameById.getOrDefault(e.getCourseId(), "Unknown course"));
        String time = trimSeconds(e.getStartTime()) + " – " + trimSeconds(e.getEndTime());
        String room = (e.getRoom() != null && !e.getRoom().isEmpty()) ? "  •  " + e.getRoom() : "";
        h.tvExamMeta.setText(e.getExamDate() + "  •  " + time + room);
        h.tvExamTypeBadge.setText(capitalize(e.getExamType()));
        h.btnDelete.setOnClickListener(v -> onDelete.onDelete(e));
    }
    @Override public int getItemCount() { return list.size(); }

    private static String trimSeconds(String t) { return (t != null && t.length() >= 5) ? t.substring(0, 5) : (t == null ? "" : t); }
    private static String capitalize(String s) { return (s == null || s.isEmpty()) ? "" : Character.toUpperCase(s.charAt(0)) + s.substring(1); }

    static class VH extends RecyclerView.ViewHolder {
        TextView tvCourseName, tvExamMeta, tvExamTypeBadge;
        ImageButton btnDelete;
        VH(View v) {
            super(v);
            tvCourseName = v.findViewById(R.id.tvCourseName);
            tvExamMeta = v.findViewById(R.id.tvExamMeta);
            tvExamTypeBadge = v.findViewById(R.id.tvExamTypeBadge);
            btnDelete = v.findViewById(R.id.btnDelete);
        }
    }
}
