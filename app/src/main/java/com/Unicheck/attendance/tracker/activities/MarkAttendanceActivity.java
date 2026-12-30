package com.Unicheck.attendance.tracker.activities;
import android.app.DatePickerDialog;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.widget.Toolbar;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.Unicheck.attendance.tracker.R;
import com.Unicheck.attendance.tracker.adapters.AttendanceMarkAdapter;
import com.Unicheck.attendance.tracker.database.DatabaseHelper;
import com.Unicheck.attendance.tracker.models.AttendanceRecord;
import com.Unicheck.attendance.tracker.models.Student;
import com.Unicheck.attendance.tracker.utils.DateUtils;
import com.Unicheck.attendance.tracker.utils.SessionManager;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

public class MarkAttendanceActivity extends BaseActivity {
    private String classId;
    private String selectedDate;
    private DatabaseHelper db;
    private SessionManager session;
    private AttendanceMarkAdapter adapter;
    private List<Student> studentList;
    private TextView tvDate;

    @Override
    protected boolean isStatusBarLight() {
        return false;
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_mark_attendance);
        setupInsets(findViewById(android.R.id.content));
        classId = getIntent().getStringExtra("class_id");
        if(classId==null){finish();return;}
        String cn = getIntent().getStringExtra("class_name");
        Toolbar tb=findViewById(R.id.toolbar); setSupportActionBar(tb);
        if(getSupportActionBar()!=null){getSupportActionBar().setDisplayHomeAsUpEnabled(true);getSupportActionBar().setTitle("Mark — "+cn);}
        db=new DatabaseHelper(this); session=new SessionManager(this);
        studentList=new ArrayList<>(); selectedDate=DateUtils.getCurrentDate();
        tvDate=findViewById(R.id.tvSelectedDate);
        adapter=new AttendanceMarkAdapter(studentList);
        RecyclerView rv=findViewById(R.id.recyclerMarkAttendance);
        rv.setLayoutManager(new LinearLayoutManager(this)); rv.setAdapter(adapter);
        findViewById(R.id.btnPickDate).setOnClickListener(v->pickDate());
        findViewById(R.id.btnMarkAllPresent).setOnClickListener(v->{
            for(Student s:adapter.getStudents()) s.setAttendanceStatus("present");
            adapter.notifyDataSetChanged();
        });
        findViewById(R.id.btnMarkAllAbsent).setOnClickListener(v->{
            for(Student s:adapter.getStudents()) s.setAttendanceStatus("absent");
            adapter.notifyDataSetChanged();
        });
        findViewById(R.id.btnSaveAttendance).setOnClickListener(v->saveAttendance());
        loadForDate(selectedDate);
    }

    private void pickDate(){
        Calendar c=Calendar.getInstance();
        new DatePickerDialog(this,(v,y,m,d)->{
            selectedDate=String.format(Locale.getDefault(),"%04d-%02d-%02d",y,m+1,d);
            loadForDate(selectedDate);
        },c.get(Calendar.YEAR),c.get(Calendar.MONTH),c.get(Calendar.DAY_OF_MONTH)).show();
    }

    private void loadForDate(String date){
        tvDate.setText(DateUtils.toDisplayDate(date));
        List<Student> fresh=db.getStudentsByClass(classId);
        for(Student s:fresh){
            String ex=db.getAttendanceStatus(s.getId(),classId,date);
            s.setAttendanceStatus(ex!=null?ex:"present");
        }
        adapter.update(fresh);
    }

    private void saveAttendance(){
        List<Student> students=adapter.getStudents();
        if(students.isEmpty()){Toast.makeText(this,"No students in class.",Toast.LENGTH_SHORT).show();return;}
        String now=DateUtils.getCurrentDateTime();
        String owner=session.getUserId();
        for(Student s:students){
            AttendanceRecord r=new AttendanceRecord();
            r.setStudentId(s.getId()); r.setClassId(classId);
            r.setDate(selectedDate); r.setStatus(s.getAttendanceStatus());
            r.setUploaded(false); r.setCreatedAt(now); r.setOwnerId(owner);
            db.upsertAttendance(r);
        }
        Toast.makeText(this,"Attendance saved for "+DateUtils.toDisplayDate(selectedDate)+"!",Toast.LENGTH_SHORT).show();
        finish();
    }
    @Override public boolean onSupportNavigateUp(){finish();return true;}
}
