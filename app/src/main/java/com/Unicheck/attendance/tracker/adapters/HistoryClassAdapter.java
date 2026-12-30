package com.Unicheck.attendance.tracker.adapters;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.Unicheck.attendance.tracker.R;
import com.Unicheck.attendance.tracker.models.ClassModel;
import java.util.List;

public class HistoryClassAdapter extends RecyclerView.Adapter<HistoryClassAdapter.VH> {
    public interface OnClick { void onClick(ClassModel m); }
    private final List<ClassModel> list;
    private final List<Integer> counts; // marked student count per class
    private final OnClick listener;
    public HistoryClassAdapter(List<ClassModel> list,List<Integer> counts,OnClick l){
        this.list=list; this.counts=counts; listener=l; }
    @NonNull @Override public VH onCreateViewHolder(@NonNull ViewGroup p,int vt){
        return new VH(LayoutInflater.from(p.getContext()).inflate(R.layout.item_history_class,p,false)); }
    @Override public void onBindViewHolder(@NonNull VH h,int pos){
        ClassModel m=list.get(pos);
        h.tvName.setText(m.getDisplayName());
        int cnt = pos<counts.size()?counts.get(pos):0;
        h.tvCount.setText(cnt+" students marked");
        h.itemView.setOnClickListener(v->listener.onClick(m)); }
    @Override public int getItemCount(){return list.size();}
    static class VH extends RecyclerView.ViewHolder{
        TextView tvName,tvCount;
        VH(View v){super(v);tvName=v.findViewById(R.id.tvClassName);tvCount=v.findViewById(R.id.tvStudentCount);}
    }
}
