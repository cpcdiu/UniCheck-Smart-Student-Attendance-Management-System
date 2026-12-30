package com.Unicheck.attendance.tracker.activities;
import android.os.Bundle;
import android.text.TextUtils;
import android.widget.Button;
import android.widget.Toast;
import androidx.appcompat.widget.Toolbar;
import com.Unicheck.attendance.tracker.R;
import com.Unicheck.attendance.tracker.database.DatabaseHelper;
import com.Unicheck.attendance.tracker.models.ClassModel;
import com.Unicheck.attendance.tracker.utils.DateUtils;
import com.Unicheck.attendance.tracker.utils.SessionManager;
import com.Unicheck.attendance.tracker.utils.UuidUtils;
import com.google.android.material.textfield.TextInputEditText;

public class CreateClassActivity extends BaseActivity {
    @Override
    protected boolean isStatusBarLight() {
        return false;
    }

    @Override protected void onCreate(Bundle b){
        super.onCreate(b); setContentView(R.layout.activity_create_class);
        setupInsets(findViewById(android.R.id.content));
        Toolbar tb=findViewById(R.id.toolbar); setSupportActionBar(tb);
        if(getSupportActionBar()!=null){getSupportActionBar().setDisplayHomeAsUpEnabled(true);getSupportActionBar().setTitle("Create Class");}
        DatabaseHelper db=new DatabaseHelper(this);
        SessionManager session=new SessionManager(this);
        TextInputEditText etName=findViewById(R.id.etClassName);
        TextInputEditText etSec=findViewById(R.id.etSection);
        Button btn=findViewById(R.id.btnSaveClass);
        btn.setOnClickListener(v->{
            String name=etName.getText().toString().trim();
            if(TextUtils.isEmpty(name)){etName.setError("Enter class name");return;}
            ClassModel c=new ClassModel();
            // Client-generated UUID — usable offline immediately, syncs to
            // Supabase with this exact same id once Upload is pressed.
            c.setId(UuidUtils.generate());
            c.setClassName(name); c.setSection(etSec.getText().toString().trim());
            c.setOwnerId(session.getUserId()); c.setCreatedAt(DateUtils.getCurrentDateTime());
            c.setUploaded(false);
            db.insertClass(c);
            Toast.makeText(this,"Class created!",Toast.LENGTH_SHORT).show();
            finish();
        });
    }
    @Override public boolean onSupportNavigateUp(){finish();return true;}
}
