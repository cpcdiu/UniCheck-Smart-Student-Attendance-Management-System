package com.Unicheck.attendance.tracker.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.Unicheck.attendance.tracker.R;
import com.Unicheck.attendance.tracker.models.AdminClassRatioSummary;

import java.util.List;
import java.util.Locale;

public class AdminRatioAdapter extends RecyclerView.Adapter<AdminRatioAdapter.VH> {

    private final List<AdminClassRatioSummary> list;

    public AdminRatioAdapter(List<AdminClassRatioSummary> list) {
        this.list = list;
    }

    @NonNull @Override public VH onCreateViewHolder(@NonNull ViewGroup p, int vt) {
        return new VH(LayoutInflater.from(p.getContext()).inflate(R.layout.item_admin_teacher_ratio, p, false));
    }

    @Override public void onBindViewHolder(@NonNull VH h, int pos) {
        AdminClassRatioSummary s = list.get(pos);
        h.tvName.setText(s.className);
        h.tvSec.setText(s.section != null && !s.section.isEmpty() ? "Section: " + s.section : "No section");
        h.tvRatio.setText(String.format(Locale.US, "%.0f%%", s.ratio));
        h.tvCounts.setText(s.presentCount + " / " + s.totalEnrolled + " students");

        if (s.isLow) {
            h.tvRatio.setTextColor(h.itemView.getResources().getColor(R.color.absent_red, null));
            h.viewWarning.setVisibility(View.VISIBLE);
        } else {
            h.tvRatio.setTextColor(h.itemView.getResources().getColor(R.color.primary, null));
            h.viewWarning.setVisibility(View.GONE);
        }
    }

    @Override public int getItemCount() {
        return list.size();
    }

    static class VH extends RecyclerView.ViewHolder {
        TextView tvName, tvSec, tvRatio, tvCounts;
        View viewWarning;

        VH(View v) {
            super(v);
            tvName = v.findViewById(R.id.tvClassName);
            tvSec = v.findViewById(R.id.tvSection);
            tvRatio = v.findViewById(R.id.tvRatio);
            tvCounts = v.findViewById(R.id.tvPresentTotal);
            viewWarning = v.findViewById(R.id.viewWarningIndicator);
        }
    }
}
