package com.Unicheck.attendance.tracker.adapters;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.Unicheck.attendance.tracker.R;
import com.Unicheck.attendance.tracker.network.ProfileResponse;
import java.util.List;

public class StaffAdapter extends RecyclerView.Adapter<StaffAdapter.VH> {
    public interface Callbacks {
        void onOpenCourses(ProfileResponse staff);   // tap the row — only meaningful for teachers
        void onChangeRole(ProfileResponse staff);     // tap "Change" — promote/demote
    }
    private final List<ProfileResponse> list;
    private final Callbacks callbacks;
    private boolean showAction = true;

    public StaffAdapter(List<ProfileResponse> list, Callbacks c) { this.list = list; callbacks = c; }

    public void setShowAction(boolean show) { this.showAction = show; }

    @NonNull @Override public VH onCreateViewHolder(@NonNull ViewGroup p, int vt) {
        return new VH(LayoutInflater.from(p.getContext()).inflate(R.layout.item_staff, p, false));
    }
    @Override public void onBindViewHolder(@NonNull VH h, int pos) {
        ProfileResponse s = list.get(pos);
        h.tvName.setText(s.getFullName());
        h.tvEmail.setText(s.getEmail() != null ? s.getEmail() : "");
        boolean isAdmin = "admin".equals(s.getRole());
        h.tvRoleBadge.setText(isAdmin ? "Admin" : "Teacher");
        h.tvRoleBadge.setTextColor(h.itemView.getResources().getColor(
                isAdmin ? R.color.amber : R.color.present_green, null));
        h.tvRoleBadge.setBackgroundResource(isAdmin ? R.drawable.bg_chip_amber : R.drawable.bg_chip_present);

        h.itemView.setOnClickListener(v -> callbacks.onOpenCourses(s));
        h.tvPromoteAction.setVisibility(showAction ? View.VISIBLE : View.GONE);
        h.tvPromoteAction.setOnClickListener(v -> callbacks.onChangeRole(s));
    }
    @Override public int getItemCount() { return list.size(); }

    static class VH extends RecyclerView.ViewHolder {
        TextView tvName, tvEmail, tvRoleBadge, tvPromoteAction;
        VH(View v) {
            super(v);
            tvName = v.findViewById(R.id.tvName);
            tvEmail = v.findViewById(R.id.tvEmail);
            tvRoleBadge = v.findViewById(R.id.tvRoleBadge);
            tvPromoteAction = v.findViewById(R.id.tvPromoteAction);
        }
    }
}
