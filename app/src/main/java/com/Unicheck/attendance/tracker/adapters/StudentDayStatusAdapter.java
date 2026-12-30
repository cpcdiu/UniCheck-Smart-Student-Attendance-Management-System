package com.Unicheck.attendance.tracker.adapters;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;
import com.Unicheck.attendance.tracker.R;
import com.Unicheck.attendance.tracker.models.StudentDayStatus;
import java.util.List;

public class StudentDayStatusAdapter extends RecyclerView.Adapter<StudentDayStatusAdapter.VH> {
    private final List<StudentDayStatus> list;
    public StudentDayStatusAdapter(List<StudentDayStatus> l){ list=l; }
    @NonNull @Override public VH onCreateViewHolder(@NonNull ViewGroup p,int vt){
        return new VH(LayoutInflater.from(p.getContext()).inflate(R.layout.item_day_status,p,false)); }
    @Override public void onBindViewHolder(@NonNull VH h,int pos){
        StudentDayStatus s=list.get(pos);
        h.tvName.setText(s.getStudentName());
        h.tvId.setText("ID: "+s.getStudentIdNumber());
        switch(s.getStatus()){
            case "present":
                h.tvStatus.setText("Present"); h.tvStatus.setBackgroundResource(R.drawable.bg_chip_present);
                h.tvStatus.setTextColor(ContextCompat.getColor(h.itemView.getContext(), R.color.present_green)); break;
            case "absent":
                h.tvStatus.setText("Absent");  h.tvStatus.setBackgroundResource(R.drawable.bg_chip_absent);
                h.tvStatus.setTextColor(ContextCompat.getColor(h.itemView.getContext(), R.color.absent_red)); break;
            default:
                h.tvStatus.setText("—");       h.tvStatus.setBackgroundResource(R.drawable.bg_icon_tile_neutral);
                h.tvStatus.setTextColor(ContextCompat.getColor(h.itemView.getContext(), R.color.text_tertiary)); break;
        }
    }
    @Override public int getItemCount(){return list.size();}
    static class VH extends RecyclerView.ViewHolder{
        TextView tvName,tvId,tvStatus;
        VH(View v){super(v);tvName=v.findViewById(R.id.tvStudentName);tvId=v.findViewById(R.id.tvStudentId);tvStatus=v.findViewById(R.id.tvDayStatus);}
    }
}
