package com.Unicheck.attendance.tracker.adapters;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.Unicheck.attendance.tracker.R;
import com.Unicheck.attendance.tracker.models.Student;
import java.util.List;

public class AttendanceMarkAdapter extends RecyclerView.Adapter<AttendanceMarkAdapter.VH> {
    private final List<Student> students;
    public AttendanceMarkAdapter(List<Student> s){ students=s; }
    public List<Student> getStudents(){ return students; }
    public void update(List<Student> s){ students.clear(); students.addAll(s); notifyDataSetChanged(); }
    @NonNull @Override public VH onCreateViewHolder(@NonNull ViewGroup p,int vt){
        return new VH(LayoutInflater.from(p.getContext()).inflate(R.layout.item_attendance_mark,p,false)); }
    @Override public void onBindViewHolder(@NonNull VH h,int pos){
        Student s=students.get(pos);
        h.tvName.setText(s.getStudentName());
        h.tvId.setText(s.getStudentIdNumber());
        h.rg.setOnCheckedChangeListener(null);
        if("absent".equals(s.getAttendanceStatus())) h.rbA.setChecked(true);
        else h.rbP.setChecked(true);
        h.rg.setOnCheckedChangeListener((g,id)->{
            int p2=h.getAdapterPosition(); if(p2==RecyclerView.NO_POSITION) return;
            students.get(p2).setAttendanceStatus(id==R.id.rbPresent?"present":"absent");
        });
    }
    @Override public int getItemCount(){return students.size();}
    static class VH extends RecyclerView.ViewHolder{
        TextView tvName,tvId; RadioGroup rg; RadioButton rbP,rbA;
        VH(View v){super(v);tvName=v.findViewById(R.id.tvStudentName);tvId=v.findViewById(R.id.tvStudentId);
                   rg=v.findViewById(R.id.rgStatus);rbP=v.findViewById(R.id.rbPresent);rbA=v.findViewById(R.id.rbAbsent);}
    }
}
