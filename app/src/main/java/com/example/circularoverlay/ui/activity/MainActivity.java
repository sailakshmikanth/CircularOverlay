package com.example.circularoverlay.ui.activity;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.circularoverlay.R;
import com.example.circularoverlay.service.circleService;

public class MainActivity extends AppCompatActivity {
    private static final int REQUEST_OVERLAY_PERMISSION = 1001;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        checkOverlayPermission();//checking overlay permission
    }


    private void checkOverlayPermission() {
        if(Settings.canDrawOverlays(this)){ // checking overlay permission
            startservice();
        }
        else{
            Intent it = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:"+getPackageName()));
            startActivityForResult(it,REQUEST_OVERLAY_PERMISSION);
            Toast.makeText(this, "Overlay permission granted", Toast.LENGTH_SHORT).show();
            startservice();
        }
    }

    // starting a service
    private void startservice() {
        startService(new Intent(this, circleService.class));
    }
}