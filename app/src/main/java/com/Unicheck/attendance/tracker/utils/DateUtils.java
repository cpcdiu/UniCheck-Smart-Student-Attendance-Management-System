package com.Unicheck.attendance.tracker.utils;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
public class DateUtils {
    public static String getCurrentDate(){return new SimpleDateFormat("yyyy-MM-dd",Locale.getDefault()).format(new Date());}
    public static String getCurrentDateTime(){return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss",Locale.getDefault()).format(new Date());}
    public static String toDisplayDate(String raw){
        try{Date d=new SimpleDateFormat("yyyy-MM-dd",Locale.getDefault()).parse(raw);
            return new SimpleDateFormat("MMM dd, yyyy",Locale.getDefault()).format(d);}
        catch(ParseException e){return raw;}
    }
    public static String toDisplayDateShort(String raw){
        try{Date d=new SimpleDateFormat("yyyy-MM-dd",Locale.getDefault()).parse(raw);
            return new SimpleDateFormat("dd MMM",Locale.getDefault()).format(d);}
        catch(ParseException e){return raw;}
    }
}
