package com.Unicheck.attendance.tracker.utils;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
public class NetworkUtils {
    /** Modern API-29+ connectivity check. */
    public static boolean isConnected(Context ctx){
        ConnectivityManager cm=(ConnectivityManager)ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
        if(cm==null) return false;
        Network net=cm.getActiveNetwork();
        if(net==null) return false;
        NetworkCapabilities cap=cm.getNetworkCapabilities(net);
        return cap!=null&&(cap.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                         ||cap.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
                         ||cap.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET));
    }
}
