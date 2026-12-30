package com.Unicheck.attendance.tracker.adapters;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.Unicheck.attendance.tracker.R;
import com.Unicheck.attendance.tracker.models.Student;
import java.util.List;

public class StudentAdapter extends RecyclerView.Adapter<StudentAdapter.VH> {
    public interface OnDelete { void onDelete(Student s, int pos); }
    private final List<Student> list;
    private final OnDelete onDelete;
    public StudentAdapter(List<Student> list, OnDelete d){ this.list=list; onDelete=d; }
    public void updateList(List<Student> newList){ list.clear(); list.addAll(newList); notifyDataSetChanged(); }
    @NonNull @Override public VH onCreateViewHolder(@NonNull ViewGroup p,int vt){
        return new VH(LayoutInflater.from(p.getContext()).inflate(R.layout.item_student,p,false)); }
    @Override public void onBindViewHolder(@NonNull VH h,int pos){
        Student s=list.get(pos);
        h.tvName.setText(s.getStudentName());
        h.tvId.setText("ID: "+s.getStudentIdNumber());
        h.btnDelete.setOnClickListener(v->{ int p2=h.getAdapterPosition(); if(p2!=RecyclerView.NO_POSITION) onDelete.onDelete(list.get(p2),p2); }); }
    @Override public int getItemCount(){return list.size();}
    static class VH extends RecyclerView.ViewHolder{
        TextView tvName,tvId; ImageButton btnDelete;
        VH(View v){super(v);tvName=v.findViewById(R.id.tvStudentName);tvId=v.findViewById(R.id.tvStudentId);btnDelete=v.findViewById(R.id.btnDeleteStudent);}
    }
}
