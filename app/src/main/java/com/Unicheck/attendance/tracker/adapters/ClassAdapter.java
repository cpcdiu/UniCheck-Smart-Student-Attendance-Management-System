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

public class ClassAdapter extends RecyclerView.Adapter<ClassAdapter.VH> {
    public interface OnClick { void onClick(ClassModel m); }
    private final List<ClassModel> list;
    private final OnClick listener;
    public ClassAdapter(List<ClassModel> list, OnClick l){ this.list=list; listener=l; }
    @NonNull @Override public VH onCreateViewHolder(@NonNull ViewGroup p,int vt){
        return new VH(LayoutInflater.from(p.getContext()).inflate(R.layout.item_class,p,false)); }
    @Override public void onBindViewHolder(@NonNull VH h,int pos){
        ClassModel m=list.get(pos);
        h.tvName.setText(m.getClassName());
        h.tvSection.setText((m.getSection()!=null&&!m.getSection().isEmpty())?"Section: "+m.getSection():"No section set");
        h.itemView.setOnClickListener(v->listener.onClick(m)); }
    @Override public int getItemCount(){return list.size();}
    static class VH extends RecyclerView.ViewHolder{
        TextView tvName,tvSection;
        VH(View v){super(v);tvName=v.findViewById(R.id.tvClassName);tvSection=v.findViewById(R.id.tvSection);}
    }
}
